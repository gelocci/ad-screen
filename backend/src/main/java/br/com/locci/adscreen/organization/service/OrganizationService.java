package br.com.locci.adscreen.organization.service;

import java.util.Locale;
import java.text.Normalizer;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class OrganizationService {

    /** O slug vira endereço, e cada parte de um endereço tem até 63 letras. Sobra lugar para o sufixo. */
    private static final int MAX_SLUG = 54;
    /** Endereços que podem ser nossos, ou que passariam por nossos. Os mesmos da migração V27. */
    private static final Set<String> RESERVED = Set.of("www", "admin", "platform", "adscreen", "gelocci", "login",
            "auth", "conta", "account", "register", "activate", "tv", "api", "app", "mail", "email", "smtp", "ftp",
            "static", "cdn", "status", "suporte", "support", "ajuda", "help", "pagamento", "billing");

    private static final String TAKEN = "Este endereço já é de outra organização. Escolha outro.";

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
        String slug = slugFrom(requireName(name));
        if (slug.isEmpty()) {
            slug = "local";
        }
        if (RESERVED.contains(slug) || organizationRepository.existsBySlug(slug)) {
            slug += "-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return organizationRepository.save(Organization.create(name.strip(), slug));
    }

    /** Cria com o endereço que a pessoa escolheu: se ele não estiver livre, ela escolhe outro. */
    public Organization createNamed(final String name, final String address) {
        requireName(name);
        AddressCheck check = checkAddress(address);
        if (!check.slug().equals(address.strip().toLowerCase(Locale.ROOT))) {
            throw new IllegalArgumentException("No endereço use só letras sem acento, números e hífen.");
        }
        if (check.state() != AddressState.FREE) {
            throw new IllegalArgumentException(check.state() == AddressState.TAKEN
                    ? TAKEN : "Este nome é reservado para o sistema. Escreva outro.");
        }
        try {
            return organizationRepository.saveAndFlush(Organization.create(name.strip(), check.slug()));
        } catch (DataIntegrityViolationException e) {
            // outra pessoa ficou com ele entre a conferência e agora
            throw new IllegalArgumentException(TAKEN);
        }
    }

    public enum AddressState { EMPTY, FREE, TAKEN, REFUSED }

    /** ideas: outros endereços livres, quando este já tem dono ou é reservado. */
    public record AddressCheck(String slug, AddressState state, List<String> ideas) {
    }

    /** Transforma o texto em endereço e diz se ele está livre. */
    public AddressCheck checkAddress(final String text) {
        String slug = slugFrom(text == null ? "" : text);
        if (slug.isEmpty()) return new AddressCheck("", AddressState.EMPTY, List.of());
        if (RESERVED.contains(slug)) return new AddressCheck(slug, AddressState.REFUSED, ideas(slug, "loja", "tv", "2", "3"));
        if (!organizationRepository.existsBySlug(slug)) return new AddressCheck(slug, AddressState.FREE, List.of());
        return new AddressCheck(slug, AddressState.TAKEN, ideas(slug, "2", "3", "4", "loja", "oficial", "5", "6", "7"));
    }

    private List<String> ideas(String slug, String... ends) {
        return Stream.of(ends).map(end -> slug + "-" + end)
                .filter(idea -> idea.length() <= MAX_SLUG && !organizationRepository.existsBySlug(idea)).limit(2).toList();
    }

    private static String slugFrom(String text) {
        String slug = Normalizer.normalize(text.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        return slug.substring(0, Math.min(slug.length(), MAX_SLUG)).replaceAll("-$", "");
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank() || name.strip().length() > 100) {
            throw new IllegalArgumentException("Dê um nome de até 100 caracteres.");
        }
        return name;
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
