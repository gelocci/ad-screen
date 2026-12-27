package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class ScreenService {

    private static final Duration IDENTIFY = Duration.ofSeconds(20);

    private final ScreenRepository screenRepository;
    private final OrganizationRepository organizationRepository;
    private final Cities cities;
    private final WallService wallService;

    public ScreenService(
            ScreenRepository screenRepository,
            OrganizationRepository organizationRepository,
            Cities cities,
            WallService wallService
    ) {
        this.wallService = wallService;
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
        Screen screen = findById(screenId);
        screen.rename(r.name());
        screen.locate(r.place(), cityLabel(r.city()));
        screen.changeHours(r.opensAt(), r.closesAt());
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
        screen.changeFooter(s.footer(), s.ticker(), s.storeHours(), s.storeContact());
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
        leaveWall(screenId);
        screenRepository.deletePlacements(screenId);
        screenRepository.deleteSignal(screenId);
        findById(screenId).release();
    }

    /** Apaga a TV e a programação dela. Se o aparelho ainda estiver ligado, ele volta como uma TV nova, com QR code. */
    public void delete(UUID screenId) {
        leaveWall(screenId);
        screenRepository.deleteWithEverything(findById(screenId).getId());
    }

    /** Apaga as TVs que abriram o QR code, nunca foram ativadas e estão fechadas há mais de uma hora. */
    public int deleteAbandoned() {
        return screenRepository.deleteAbandoned(Instant.now().minus(1, ChronoUnit.HOURS));
    }

    public Screen assignOrganization(UUID screenId, UUID organizationId) {
        Screen screen = findById(screenId);

        Organization organization = organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Estabelecimento não encontrado."));

        boolean alreadyThere = screen.getOrganization() != null
                && screen.getOrganization().getId().equals(organizationId);
        if (!alreadyThere && screenRepository.countByOrganization_Id(organizationId) >= organization.getScreenLimit()) {
            throw new IllegalArgumentException(organization.getScreenLimit() == 0
                    ? organization.getName() + " ainda não tem pontos. Contrate o primeiro e leia o QR code de novo."
                    : "Os pontos de " + organization.getName() + " já estão em uso ("
                        + organization.getScreenLimit() + "). Contrate mais ou desative uma TV.");
        }

        if (!alreadyThere) {
            leaveWall(screenId);
            screen.assignOrganization(organization, nextNumber(organizationId));
        }
        return screenRepository.save(screen);
    }

    /** O menor número livre. Quem chama já segura o estabelecimento, então duas TVs não pegam o mesmo. */
    private int nextNumber(UUID organizationId) {
        Set<Integer> taken = new HashSet<>(screenRepository.findNumbers(organizationId));
        int number = 1;
        while (taken.contains(number)) {
            number++;
        }
        return number;
    }

    /** O aparelho novo fica no lugar do antigo, com o cadastro, a programação e o painel. O antigo volta ao QR code. */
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

        int number = old.getNumber();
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
        screenRepository.deleteSignal(oldId);
        return findById(newId);
    }
}
