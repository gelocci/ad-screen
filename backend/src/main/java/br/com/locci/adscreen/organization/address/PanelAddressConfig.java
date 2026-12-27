package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.admin.service.AdminContextService;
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

/** Quem abre o painel no endereço principal vai para o da organização: depois do login e nos links antigos. */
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
            if (!"GET".equals(request.getMethod()) || OrganizationAddress.currentId().isPresent()
                    || context.isSuperAdmin(person)) {
                return true;
            }
            Organization organization = context.resolveCurrentOrg(person, request, response);
            String page = request.getRequestURI().substring("/admin".length());
            String query = request.getQueryString();
            response.sendRedirect(address.of(organization) + (page.isEmpty() ? "/" : page)
                    + (query == null ? "" : "?" + query));
            return false;
        }
    }
}
