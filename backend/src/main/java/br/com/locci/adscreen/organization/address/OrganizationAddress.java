package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Cada organização tem o próprio endereço: padaria-da-bia.adscreen.gelocci.com.br. O endereço diz em qual
 * organização a pessoa está; quem confere se ela pode entrar continua sendo o AdminContextService.
 * Sem ORGANIZATION_DOMAIN tudo fica em um endereço só, com o painel em /admin.
 */
@Component
public class OrganizationAddress {

    static final String CURRENT = OrganizationAddress.class.getName() + ".current";

    private final String domain;

    public OrganizationAddress(@Value("${app.organization-domain:}") String domain) {
        this.domain = domain.strip().toLowerCase(Locale.ROOT);
    }

    public boolean enabled() {
        return !domain.isEmpty();
    }

    /** O nome antes do domínio, ou vazio quando o endereço é o principal. */
    Optional<String> slugOf(HttpServletRequest request) {
        return enabled() ? slugOf(request.getServerName()) : Optional.empty();
    }

    private Optional<String> slugOf(String host) {
        String name = host == null ? "" : host.toLowerCase(Locale.ROOT);
        return name.endsWith("." + domain)
                ? Optional.of(name.substring(0, name.length() - domain.length() - 1)) : Optional.empty();
    }

    /** O domínio dos cookies da sessão, para o login valer em todos os endereços. Nulo quando só há um. */
    public String cookieDomain(HttpServletRequest request) {
        boolean ours = enabled() && (domain.equalsIgnoreCase(request.getServerName()) || slugOf(request).isPresent());
        return ours ? domain : null;
    }

    /** A organização do endereço aberto agora. */
    public static Optional<UUID> currentId() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? Optional.ofNullable((UUID) attributes.getRequest().getAttribute(CURRENT)) : Optional.empty();
    }

    /** O que vem depois do nome da organização e do ponto. */
    public String domain() {
        return domain;
    }

    /** O começo do endereço principal, sem barra no fim: landing, login, cadastro e ativação da TV ficam nele. */
    public String main() {
        var here = ServletUriComponentsBuilder.fromCurrentContextPath();
        return (enabled() ? here.host(domain) : here).toUriString();
    }

    public String of(Organization organization) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .host(organization.getSlug() + "." + domain).toUriString();
    }

    /** Para onde voltar depois do login: uma página deste site ou de uma organização. */
    public String safeTarget(String target, String otherwise) {
        if (target == null || target.chars().anyMatch(c -> c == '\\' || c <= ' ')) {
            return otherwise;
        }
        if (target.startsWith("/")) {
            // "//outro.com" o navegador trata como endereço externo
            return target.startsWith("//") ? otherwise : target;
        }
        try {
            URI uri = URI.create(target);
            boolean ours = enabled() && uri.getRawUserInfo() == null && uri.getScheme() != null
                    && uri.getScheme().matches("https?") && uri.getHost() != null && slugOf(uri.getHost()).isPresent();
            return ours ? target : otherwise;
        } catch (IllegalArgumentException e) {
            return otherwise;
        }
    }
}
