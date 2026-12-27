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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ScreenService {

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

    /** Tudo o que se escolhe na tela da TV, de uma vez: com um campo errado, nada muda. */
    public void configure(UUID screenId, ScreenSettings s) {
        Screen screen = findById(screenId);
        screen.configure(s.name(), s.acceptsThirdParty(), s.transition());
        screen.changeCity(cityLabel(s.city()));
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
        }
        screen.assignOrganization(organization);
        return screenRepository.save(screen);
    }
}
