package br.com.locci.adscreen.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Dois endereços para o painel: /platform de quem administra o AdScreen e /admin dos estabelecimentos.
 * As telas em comum escrevem os links com /admin; servidas em /platform, os links e redirecionamentos
 * saem com /platform. Quem pode entrar em cada um é o SecurityConfig que decide.
 */
class PanelAddressFilter extends OncePerRequestFilter {

    private static final String CUSTOMER = "/admin";
    private static final String PLATFORM = "/platform";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isUnder(CUSTOMER, path) && "GET".equals(request.getMethod()) && isSuperAdmin()) {
            String query = request.getQueryString();
            response.sendRedirect(toPlatform(path) + (query == null ? "" : "?" + query));
            return;
        }
        chain.doFilter(request, isUnder(PLATFORM, path) ? new PlatformLinks(response) : response);
    }

    private static boolean isUnder(String base, String url) {
        return url.startsWith(base) && (url.length() == base.length() || "/?#".indexOf(url.charAt(base.length())) >= 0);
    }

    private static String toPlatform(String url) {
        return isUnder(CUSTOMER, url) ? PLATFORM + url.substring(CUSTOMER.length()) : url;
    }

    private static boolean isSuperAdmin() {
        Authentication person = SecurityContextHolder.getContext().getAuthentication();
        return person != null && person.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPERADMIN".equals(a.getAuthority()));
    }

    private static class PlatformLinks extends HttpServletResponseWrapper {
        PlatformLinks(HttpServletResponse response) {
            super(response);
        }

        @Override
        public String encodeURL(String url) {
            return super.encodeURL(toPlatform(url));
        }

        @Override
        public String encodeRedirectURL(String url) {
            return super.encodeRedirectURL(toPlatform(url));
        }
    }
}
