package br.com.locci.adscreen.organization.service;

import java.util.Locale;
import java.text.Normalizer;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OrganizationService {

    /** O slug vira endereço, e cada parte de um endereço tem até 63 letras. Sobra lugar para o sufixo. */
    private static final int MAX_SLUG = 54;
    /** Endereços que podem ser nossos, ou que passariam por nossos. Os mesmos da migração V27. */
    private static final Set<String> RESERVED = Set.of("www", "admin", "platform", "adscreen", "gelocci", "login",
            "auth", "conta", "account", "register", "activate", "tv", "api", "app", "mail", "email", "smtp", "ftp",
            "static", "cdn", "status", "suporte", "support", "ajuda", "help", "pagamento", "billing");

    private final OrganizationRepository organizationRepository;

    public OrganizationService(final OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public Organization create(final Organization organization) {
        if (organizationRepository.existsBySlug(organization.getSlug())) {
            throw new IllegalArgumentException("Organization slug already exists.");
        }

        return organizationRepository.save(organization);
    }

    /** Cria a partir do nome. Dois lugares podem ter o mesmo nome, então o identificador ganha um sufixo. */
    public Organization createNamed(final String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Dê um nome de até 100 caracteres.");
        }
        String slug = Normalizer.normalize(name.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (slug.isEmpty()) {
            slug = "local";
        }
        slug = slug.substring(0, Math.min(slug.length(), MAX_SLUG)).replaceAll("-$", "");
        if (RESERVED.contains(slug) || organizationRepository.existsBySlug(slug)) {
            slug += "-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return organizationRepository.save(Organization.create(name.strip(), slug));
    }

    public Organization findById(final UUID id) {
        return organizationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found."));
    }

    public Organization findBySlug(final String slug) {
        return organizationRepository.findBySlug(slug)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found."));
    }

    public List<Organization> findAll() {
        return organizationRepository.findAllByOrderByName();
    }
}
