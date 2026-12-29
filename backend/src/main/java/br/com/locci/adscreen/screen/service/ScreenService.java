package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.audit.AuditKind;
import br.com.locci.adscreen.audit.AuditTrail;
import br.com.locci.adscreen.common.PhotoType;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.entity.OrganizationLogo;
import br.com.locci.adscreen.organization.repository.OrganizationLogoRepository;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@Transactional
public class ScreenService {

    private static final int MAX_DRAFTS = 50;
    private static final Duration IDENTIFY = Duration.ofSeconds(20);

    private final ScreenRepository screenRepository;
    private final OrganizationRepository organizationRepository;
    private final Cities cities;
    private final WallService wallService;
    private final ScreenTermRepository termRepository;
    private final OrganizationLogoRepository logoRepository;
    private final AuditTrail audit;

    public ScreenService(
            ScreenRepository screenRepository,
            OrganizationRepository organizationRepository,
            Cities cities,
            WallService wallService,
            ScreenTermRepository termRepository,
            OrganizationLogoRepository logoRepository,
            AuditTrail audit
    ) {
        this.audit = audit;
        this.wallService = wallService;
        this.termRepository = termRepository;
        this.logoRepository = logoRepository;
        this.cities = cities;
        this.screenRepository = screenRepository;
        this.organizationRepository = organizationRepository;
    }

    public Screen createPending(String name, String description) {
        Screen screen = Screen.create(name, description);
        return screenRepository.save(screen);
    }

    // compatibilidade com a Fase 3
    public Screen createPendingScreen(String name, String description) {
        return createPending(name, description);
    }

    @Transactional(readOnly = true)
    public Screen findById(UUID id) {
        return screenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Screen não encontrada."));
    }

    @Transactional(readOnly = true)
    public List<Screen> findAll() {
        return screenRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Screen> findByOrganizationId(UUID organizationId) {
        return screenRepository.findByOrganization_Id(organizationId);
    }

    @Transactional(readOnly = true)
    public List<Screen> findByOrganizationIdAndStatus(UUID organizationId, ScreenStatus status) {
        return screenRepository.findByOrganization_IdAndStatus(organizationId, status);
    }

    public void rename(UUID screenId, String name) {
        findById(screenId).rename(name);
    }

    public void configure(UUID screenId, String name, boolean acceptsThirdParty, Transition transition) {
        findById(screenId).configure(name, acceptsThirdParty, transition);
    }

    /** Com um campo errado, nada muda. */
    public void register(UUID screenId, ScreenRegistration r) {
        apply(findById(screenId), r);
    }

    /** Cadastra uma TV a mais, que fica inativa até ser paga. As vagas já pagas não são para ela, nem os números delas. */
    public Screen enroll(UUID organizationId, ScreenRegistration r) {
        Organization organization = lock(organizationId);
        if (screenRepository.countByOrganization_IdAndStatus(organizationId, ScreenStatus.INACTIVE) >= MAX_DRAFTS) {
            throw new IllegalArgumentException("Você já tem " + MAX_DRAFTS + " TVs por ativar. Ative ou exclua algumas antes.");
        }
        Screen screen = Screen.create("TV", null);
        apply(screen, r);
        screen.enroll(organization, nextNumber(organizationId, freePoints(organizationId)));
        return screenRepository.save(screen);
    }

    /** Cadastra a TV de uma vaga que já está paga. Falta só o aparelho. */
    public Screen enrollPaid(UUID organizationId, int number, ScreenRegistration r) {
        Organization organization = lock(organizationId);
        if (freePoints(organizationId) == 0) {
            throw new IllegalArgumentException("Essa TV já foi cadastrada.");
        }
        Screen screen = Screen.create("TV", null);
        apply(screen, r);
        boolean taken = number < 1 || screenRepository.findNumbers(organizationId).contains(number);
        int own = taken ? nextNumber(organizationId, 0) : number;
        var term = vacantTerm(organizationId, own);
        screen.enroll(organization, own);
        screen.activate();
        Screen saved = screenRepository.saveAndFlush(screen); // o tempo pago aponta para ela
        term.ifPresent(t -> t.assignTo(saved.getId()));
        return saved;
    }

    /** Ativa TVs cadastradas que acabaram de ser pagas, até paidUntil. */
    public void activate(UUID organizationId, Collection<UUID> screenIds, LocalDate paidUntil) {
        lock(organizationId);
        if (screenIds.size() > freePoints(organizationId)) {
            throw new IllegalArgumentException("Faltam pontos para ativar essas TVs.");
        }
        List<Screen> drafts = drafts(organizationId).stream().filter(s -> screenIds.contains(s.getId())).toList();
        if (drafts.size() != Set.copyOf(screenIds).size()) {
            throw new IllegalArgumentException("Uma dessas TVs já foi ativada ou excluída. Confira a lista.");
        }
        drafts.forEach(Screen::activate);
        Iterator<ScreenTerm> bought = termRepository.findFree(organizationId).stream().filter(t -> t.getPaidUntil().equals(paidUntil)).iterator();
        drafts.stream().takeWhile(s -> bought.hasNext()).forEach(s -> bought.next().assignTo(s.getId()));
    }

    /** O tempo pago da vaga com este número, se ela tiver prazo. Chamar antes de a TV ocupar a vaga. */
    private Optional<ScreenTerm> vacantTerm(UUID organizationId, int number) {
        Set<Integer> taken = new HashSet<>(screenRepository.findNumbers(organizationId));
        int before = (int) IntStream.range(1, number).filter(n -> !taken.contains(n)).count();
        return termRepository.findFree(organizationId).stream().skip(before).findFirst();
    }

    /** A vaga continua paga, sem a TV. A vencida não vale mais nada e sai junto. */
    private void freeTerm(UUID screenId) {
        termRepository.findByScreenId(screenId).ifPresent(term -> {
            term.vacate();
            if (term.isExpired()) {
                Organization organization = lock(findById(screenId).getOrganization().getId());
                organization.changeScreenLimit(Math.max(0, organization.getScreenLimit() - 1));
                termRepository.delete(term);
            }
        });
    }

    /** O tempo pago acabou: a TV fica inativa e com a tela preta. */
    @Transactional(readOnly = true)
    public boolean isExpired(UUID screenId) {
        return termRepository.findByScreenId(screenId).filter(ScreenTerm::isExpired).isPresent();
    }

    /** Nulo quando a TV não tem prazo. */
    @Transactional(readOnly = true)
    public LocalDate paidUntil(UUID screenId) {
        return termRepository.findByScreenId(screenId).map(ScreenTerm::getPaidUntil).orElse(null);
    }

    /** As que dá para pagar agora: as por pagar, as vencidas e, quando a pessoa pediu para renovar uma, as outras com prazo. */
    @Transactional(readOnly = true)
    public List<Payable> payable(UUID organizationId, Collection<UUID> chosen) {
        Map<UUID, ScreenTerm> terms = termRepository.findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream()
                .filter(t -> t.getScreenId() != null).collect(Collectors.toMap(ScreenTerm::getScreenId, t -> t));
        boolean renewing = chosen.stream().map(terms::get).anyMatch(t -> t != null && !t.isExpired());
        return screenRepository.findByOrganization_Id(organizationId).stream()
                .map(s -> new Payable(s, terms.get(s.getId())))
                .filter(p -> p.screen().isDraft() || p.term() != null && (renewing || p.term().isExpired()))
                .sorted(Comparator.comparing(p -> p.screen().getNumber())).toList();
    }

    /** term é nulo na que nunca foi paga. */
    public record Payable(Screen screen, ScreenTerm term) {

        /** Paga e no prazo: só entra no pagamento se a pessoa marcar. */
        public boolean isCurrent() {
            return term != null && !term.isExpired();
        }
    }

    /** As cadastradas que faltam pagar. */
    @Transactional(readOnly = true)
    public List<Screen> drafts(UUID organizationId) {
        return screenRepository.findByOrganization_IdAndStatus(organizationId, ScreenStatus.INACTIVE).stream()
                .sorted(Comparator.comparing(Screen::getNumber)).toList();
    }

    @Transactional(readOnly = true)
    public int freePoints(UUID organizationId) {
        int points = organizationRepository.findById(organizationId).orElseThrow().getScreenLimit();
        return Math.max(0, points - (int) active(organizationId));
    }

    private long active(UUID organizationId) {
        return screenRepository.countByOrganization_IdAndStatus(organizationId, ScreenStatus.ACTIVE);
    }

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organização não encontrada."));
    }

    private void apply(Screen screen, ScreenRegistration r) {
        screen.rename(r.name());
        screen.locate(r.place(), cityLabel(r.city()));
        screen.changeAddress(r.address());
        screen.changeHours(r.opensAt(), r.closesAt());
        screen.mount(r.mount());
    }

    /** As TVs perguntam a cada 4 segundos, então todas mostram o número por pelo menos 15. */
    public void identify(List<Screen> screens) {
        Instant until = Instant.now().plus(IDENTIFY);
        screens.forEach(s -> findById(s.getId()).identifyUntil(until));
    }

    /** A aparência inteira de uma vez: com um campo errado, nada muda. */
    public void configure(UUID screenId, ScreenSettings s) {
        Screen screen = findById(screenId);
        screen.changeTransition(s.transition());
        screen.changeLayout(s.layout(), s.columnText(), s.columnLink());
        screen.changeColumn(s.columnLogo() && changeLogo(screen, s), s.columnForecast());
        screen.changeStrip(s.strip().shows(), s.strip().text(), s.strip().api(), s.strip().every(), s.strip().still());
        screen.changeFooter(s.footer(), s.ticker(), s.storeHours(), s.storeContact());
    }

    /** Guarda o arquivo novo, se veio. Diz se a organização tem logo. */
    private boolean changeLogo(Screen screen, ScreenSettings s) {
        Organization organization = organizationRepository.findById(screen.getOrganization().getId()).orElseThrow();
        if (s.logo() != null) {
            logoRepository.save(new OrganizationLogo(organization.getId(), PhotoType.detect(s.logo()), s.logo()));
            organization.changeLogo();
        }
        if (organization.getLogoVersion() == null && s.layout() == ScreenLayout.COLUMN) {
            throw new IllegalArgumentException("Envie o seu logo.");
        }
        return organization.getLogoVersion() != null;
    }

    @Transactional(readOnly = true)
    public Optional<OrganizationLogo> findLogo(UUID screenId) {
        return Optional.ofNullable(findById(screenId).getOrganization()).flatMap(o -> logoRepository.findById(o.getId()));
    }

    /** Em branco, a TV fica sem o tempo e usa a hora de Brasília. */
    private String cityLabel(String typed) {
        if (typed == null || typed.isBlank()) {
            return null;
        }
        return cities.find(typed).map(City::label).orElseThrow(
                () -> new IllegalArgumentException("Não achei essa cidade. Escolha uma da lista, como Campinas, SP."));
    }

    /** O painel fica incompleto sem uma das TVs, então ele se desfaz. */
    private void leaveWall(UUID screenId) {
        Wall wall = findById(screenId).getWall();
        if (wall != null) {
            wallService.dissolve(wall.getId());
        }
    }

    /** Libera a vaga da TV. Os anúncios saem da programação dela. */
    public void release(UUID screenId) {
        if (findById(screenId).isAwaitingDevice()) {
            delete(screenId); // não há aparelho para voltar ao QR code
            return;
        }
        freeTerm(screenId);
        leaveWall(screenId);
        screenRepository.deletePlacements(screenId);
        screenRepository.deleteSignal(screenId);
        screenRepository.deleteHistory(screenId);
        findById(screenId).release();
    }

    /** Apaga a TV e a programação dela. Se o aparelho ainda estiver ligado, ele volta como uma TV nova, com QR code. */
    public void delete(UUID screenId) {
        Screen screen = findById(screenId);
        Organization owner = screen.getOrganization();
        audit.record(AuditKind.SCREEN, owner == null ? null : owner.getId(),
                owner == null ? "Excluiu uma TV não ativada" : "Excluiu a TV " + screen.getName(), null, screenId);
        freeTerm(screenId);
        leaveWall(screenId);
        screenRepository.deleteWithEverything(findById(screenId).getId());
    }

    /** Apaga as TVs que abriram o QR code, nunca foram ativadas e estão fechadas há mais de uma hora. */
    public int deleteAbandoned() {
        int deleted = screenRepository.deleteAbandoned(Instant.now().minus(1, ChronoUnit.HOURS));
        if (deleted > 0) {
            audit.record(AuditKind.SCREEN, null, "Limpou " + deleted + (deleted == 1 ? " TV não ativada" : " TVs não ativadas"), null, null);
        }
        return deleted;
    }

    public Screen assignOrganization(UUID screenId, UUID organizationId) {
        Screen screen = findById(screenId);

        Organization organization = lock(organizationId);

        boolean alreadyThere = screen.getOrganization() != null
                && screen.getOrganization().getId().equals(organizationId);
        if (!alreadyThere && active(organizationId) >= organization.getScreenLimit()) {
            throw new IllegalArgumentException(organization.getScreenLimit() == 0
                    ? organization.getName() + " ainda não tem pontos. Cadastre e ative a TV no painel, e leia o QR code de novo."
                    : "Os pontos de " + organization.getName() + " já estão em uso ("
                        + organization.getScreenLimit() + "). Cadastre e ative a TV no painel, ou exclua uma.");
        }

        if (!alreadyThere) {
            freeTerm(screenId);
            leaveWall(screenId);
            int number = nextNumber(organizationId, 0);
            var term = vacantTerm(organizationId, number);
            screen.assignOrganization(organization, number);
            term.ifPresent(t -> t.assignTo(screenId));
        }
        return screenRepository.save(screen);
    }

    /** O menor número livre, depois de pular alguns. Quem chama já segura o estabelecimento, então duas TVs não pegam o mesmo. */
    private int nextNumber(UUID organizationId, int skip) {
        Set<Integer> taken = new HashSet<>(screenRepository.findNumbers(organizationId));
        int number = 1;
        while (taken.contains(number) || skip-- > 0) {
            number++;
        }
        return number;
    }

    /** O aparelho novo fica no lugar do antigo, ou assume uma TV que esperava por ele, com o cadastro, a programação e o painel. O antigo volta ao QR code. */
    public Screen replaceDevice(UUID oldId, UUID newId) {
        Screen old = findById(oldId);
        Screen fresh = findById(newId);
        Organization organization = old.getOrganization();
        if (organization == null || oldId.equals(newId)) {
            throw new IllegalArgumentException("Essa TV não está mais ativa. Leia o QR code de novo.");
        }
        if (fresh.getOrganization() != null) {
            throw new IllegalArgumentException("Este aparelho já é outra TV. Desative-a antes de usá-lo aqui.");
        }
        organizationRepository.findForUpdate(organization.getId());

        termRepository.findByScreenId(oldId).ifPresent(term -> term.assignTo(newId));
        int number = old.getNumber();
        boolean awaiting = old.isAwaitingDevice();
        audit.quiet(oldId, newId);
        audit.record(AuditKind.SCREEN, organization.getId(), (awaiting ? "Ativou a TV " : "Trocou o aparelho da TV ") + old.getName(), null, newId);
        Wall wall = old.getWall();
        Integer position = old.getWallPosition();
        fresh.copySettingsFrom(old);
        old.leaveWall();
        old.release();
        screenRepository.flush(); // o número fica livre antes de passar para a outra
        fresh.assignOrganization(organization, number);
        if (wall != null) {
            fresh.joinWall(wall, position);
        }
        screenRepository.movePlacements(old, fresh);
        screenRepository.moveWallLead(oldId, newId);
        screenRepository.moveHistory(oldId, newId);
        screenRepository.deleteSignal(oldId);
        if (awaiting) {
            screenRepository.deleteWithEverything(oldId); // não há aparelho para voltar ao QR code
        }
        return findById(newId);
    }
}
