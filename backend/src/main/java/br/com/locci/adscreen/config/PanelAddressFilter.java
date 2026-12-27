package br.com.locci.adscreen.config;

import br.com.locci.adscreen.organization.address.OrganizationAddress;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.function.UnaryOperator;

/**
 * Dois endereços para o painel: /platform de quem administra o AdScreen e /admin dos estabelecimentos.
 * As telas em comum escrevem os links com /admin; servidas em /platform, os links e redirecionamentos
 * saem com /platform. No endereço de uma organização o painel é a raiz, e o /admin some deles. Quem pode entrar em cada um é o SecurityConfig que decide.
 */
class PanelAddressFilter extends OncePerRequestFilter {

    private static final String CUSTOMER = "/admin";
    private static final String PLATFORM = "/platform";

    private final OrganizationAddress address;

    PanelAddressFilter(OrganizationAddress address) {
        this.address = address;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isUnder(CUSTOMER, path) && "GET".equals(request.getMethod()) && isSuperAdmin()) {
            // a mesma conta pode administrar o AdScreen e ter organizações: na entrada ela escolhe
            if (address.enabled() && CUSTOMER.equals(path)) {
                response.sendRedirect("/choose");
                return;
            }
            String query = request.getQueryString();
            response.sendRedirect(toPlatform(path) + (query == null ? "" : "?" + query));
            return;
        }
        HttpServletResponse links = isUnder(PLATFORM, path) ? new Links(response, PanelAddressFilter::toPlatform)
                : OrganizationAddress.currentId().isPresent() ? new Links(response, PanelAddressFilter::toRoot) : response;
        chain.doFilter(request, links);
    }

    private static boolean isUnder(String base, String url) {
        return url.startsWith(base) && (url.length() == base.length() || "/?#".indexOf(url.charAt(base.length())) >= 0);
    }

    static String toPlatform(String url) {
        return isUnder(CUSTOMER, url) ? PLATFORM + url.substring(CUSTOMER.length()) : url;
    }

    private static String toRoot(String url) {
        if (!isUnder(CUSTOMER, url)) return url;
        String rest = url.substring(CUSTOMER.length());
        return rest.startsWith("/") ? rest : "/" + rest;
    }

    private static boolean isSuperAdmin() {
        Authentication person = SecurityContextHolder.getContext().getAuthentication();
        return person != null && person.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPERADMIN".equals(a.getAuthority()));
    }

    private static class Links extends HttpServletResponseWrapper {
        private final UnaryOperator<String> address;

        Links(HttpServletResponse response, UnaryOperator<String> address) {
            super(response);
            this.address = address;
        }

        @Override
        public String encodeURL(String url) {
            return super.encodeURL(address.apply(url));
        }

        @Override
        public String encodeRedirectURL(String url) {
            return super.encodeRedirectURL(address.apply(url));
        }
    }
}
