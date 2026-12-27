package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.login.NoCompanyException;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Quem abre o painel no endereço principal vai para o da organização: depois do login e nos links antigos.
 * Com mais de uma, escolhe antes. No endereço de uma organização, só entra quem é dela.
 */
@Configuration
class PanelAddressConfig implements WebMvcConfigurer {

    private final OrganizationAddress address;
    private final AdminContextService context;

    PanelAddressConfig(OrganizationAddress address, AdminContextService context) {
        this.address = address;
        this.context = context;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        if (address.enabled()) {
            registry.addInterceptor(new ToOwnAddress()).addPathPatterns("/admin", "/admin/**")
                    .excludePathPatterns("/admin/org/switch");
        }
    }

    private class ToOwnAddress implements HandlerInterceptor {
        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                throws IOException {
            Authentication person = SecurityContextHolder.getContext().getAuthentication();
            if (context.isSuperAdmin(person)) {
                return true;
            }
            if (OrganizationAddress.currentId().isPresent()) {
                if (context.getUserOrganizations(person).isEmpty()) throw new NotMemberException();
                return true;
            }
            if (!"GET".equals(request.getMethod())) {
                return true;
            }
            String page = request.getRequestURI().substring("/admin".length());
            String query = request.getQueryString();
            page = (page.isEmpty() ? "/" : page) + (query == null ? "" : "?" + query);
            List<Organization> organizations = context.getAllUserOrganizations(person);
            if (organizations.size() > 1) {
                response.sendRedirect(address.main() + "/choose"
                        + (page.equals("/") ? "" : "?page=" + URLEncoder.encode(page, StandardCharsets.UTF_8)));
                return false;
            }
            if (organizations.isEmpty()) throw new NoCompanyException();
            response.sendRedirect(address.of(organizations.get(0)) + page);
            return false;
        }
    }
}
