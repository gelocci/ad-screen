package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * No endereço da organização o painel fica na raiz: /users aqui é o /admin/users dos controllers e das telas,
 * que continuam escrevendo os links com /admin (o PanelAddressFilter os encurta na saída). Vem antes da segurança, que decide pelo endereço já traduzido.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class OrganizationAddressFilter extends OncePerRequestFilter {

    private static final String PANEL = "/admin";
    /** Arquivos das telas e a saída, iguais em qualquer endereço. */
    private static final Pattern SHARED = under("css|js|img|fonts|logout|error|favicon\\.ico");
    /** Páginas que só existem no endereço principal. */
    private static final Pattern MAIN = under("choose|login|register|invite|activate|pair|tv|tickets|vote|send|contact|examples|platform|landing|auth|oauth2|actuator");

    /** O convite é aceito no endereço da organização, antes de a pessoa ter o painel. */
    private static final Pattern INVITE = Pattern.compile("/invite/[^/;]+");

    private final OrganizationAddress address;
    private final OrganizationRepository organizations;

    OrganizationAddressFilter(OrganizationAddress address, OrganizationRepository organizations) {
        this.address = address;
        this.organizations = organizations;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> slug = address.slugOf(request);
        String path = request.getRequestURI();
        if (slug.isEmpty() || SHARED.matcher(path).matches()) {
            chain.doFilter(request, response);
            return;
        }
        boolean invite = INVITE.matcher(path).matches();
        if (!invite && MAIN.matcher(path).matches()) {
            if (!"GET".equals(request.getMethod())) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            String host = request.getServerName();
            String here = request.getRequestURL().toString();
            String query = request.getQueryString();
            response.sendRedirect(here.replaceFirst(Pattern.quote(host), host.substring(slug.get().length() + 1))
                    + (query == null ? "" : "?" + query));
            return;
        }
        Optional<Organization> organization = organizations.findBySlug(slug.get());
        if (organization.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        request.setAttribute(OrganizationAddress.CURRENT, organization.get().getId());
        chain.doFilter(invite || isUnderPanel(path) ? request : new PanelRequest(request), response);
    }

    private static Pattern under(String names) {
        return Pattern.compile("/(" + names + ")([/;].*)?", Pattern.DOTALL);
    }

    private static boolean isUnderPanel(String path) {
        return path.equals(PANEL) || path.startsWith(PANEL + "/");
    }

    private static class PanelRequest extends HttpServletRequestWrapper {
        PanelRequest(HttpServletRequest request) {
            super(request);
        }

        private static String panel(String path) {
            return "/".equals(path) ? PANEL : PANEL + path;
        }

        @Override
        public String getRequestURI() {
            return panel(super.getRequestURI());
        }

        @Override
        public String getServletPath() {
            return panel(super.getServletPath());
        }
    }
}
