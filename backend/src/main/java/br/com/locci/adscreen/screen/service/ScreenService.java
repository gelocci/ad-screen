package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ScreenService {

    private final ScreenRepository screenRepository;
    private final OrganizationRepository organizationRepository;

    public ScreenService(
            ScreenRepository screenRepository,
            OrganizationRepository organizationRepository
    ) {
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

    /** Libera a vaga da TV. Os anúncios saem da programação dela. */
    public void release(UUID screenId) {
        screenRepository.deletePlacements(screenId);
        findById(screenId).release();
    }

    public Screen assignOrganization(UUID screenId, UUID organizationId) {
        Screen screen = findById(screenId);

        Organization organization = organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Estabelecimento não encontrado."));

        boolean alreadyThere = screen.getOrganization() != null
                && screen.getOrganization().getId().equals(organizationId);
        if (!alreadyThere && screenRepository.countByOrganization_Id(organizationId) >= organization.getScreenLimit()) {
            throw new IllegalArgumentException(organization.getScreenLimit() == 0
                    ? "Nenhuma TV foi habilitada para " + organization.getName() + ". Fale com o AdScreen."
                    : "As TVs habilitadas para " + organization.getName() + " já estão em uso ("
                        + organization.getScreenLimit() + "). Desative uma ou peça mais ao AdScreen.");
        }

        screen.assignOrganization(organization);
        return screenRepository.save(screen);
    }
}
