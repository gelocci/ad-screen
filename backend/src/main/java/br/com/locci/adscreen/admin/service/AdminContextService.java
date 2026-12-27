package br.com.locci.adscreen.admin.service;

import br.com.locci.adscreen.login.NoCompanyException;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import org.springframework.ui.Model;
import org.springframework.security.access.AccessDeniedException;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationAccessService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AdminContextService {

    private static final String CURRENT_ORG_COOKIE = "currentOrgId";

    private final AppUserService appUserService;
    private final OrganizationAccessService organizationAccessService;

    public AdminContextService(
            AppUserService appUserService,
            OrganizationAccessService organizationAccessService
    ) {
        this.appUserService = appUserService;
        this.organizationAccessService = organizationAccessService;
    }

    public boolean isSuperAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERADMIN"));
    }

    public AppUser getAuthenticatedUser(Authentication authentication) {
        return appUserService.findByEmail(authentication.getName());
    }

    /** Todas as da pessoa, para escolher onde entrar e para trocar. */
    public List<Organization> getAllUserOrganizations(Authentication authentication) {
        return organizationAccessService.findOrganizationsByUserEmail(authentication.getName()).stream()
                .sorted(Comparator.comparing(Organization::getName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** As da pessoa que valem aqui: no endereço de uma organização, só ela. */
    public List<Organization> getUserOrganizations(Authentication authentication) {
        return getAllUserOrganizations(authentication).stream().filter(o -> isHere(o.getId())).toList();
    }

    private static boolean isHere(UUID organizationId) {
        return OrganizationAddress.currentId().map(organizationId::equals).orElse(true);
    }

    /** O que a pessoa pode nesta organização. Vazio quando ela não é daqui ou está em outro endereço. */
    public Optional<Access> accessIn(Authentication authentication, UUID organizationId) {
        return isHere(organizationId)
                ? organizationAccessService.findAccess(authentication.getName(), organizationId) : Optional.empty();
    }

    public boolean can(Authentication authentication, UUID organizationId, Permission permission) {
        return accessIn(authentication, organizationId).filter(a -> a.can(permission)).isPresent();
    }

    /** Basta uma das permissões. */
    public void requireAny(Authentication authentication, UUID organizationId, Permission... permissions) {
        if (Arrays.stream(permissions).noneMatch(p -> can(authentication, organizationId, p))) {
            throw new AccessDeniedException("Peça a um administrador da organização para liberar isso para você.");
        }
    }

    /** Editar anúncios e a programação das TVs da organização. O superadmin também pode. */
    public boolean canEdit(Authentication authentication, UUID organizationId) {
        return isSuperAdmin(authentication) || can(authentication, organizationId, Permission.ADS);
    }

    public void requireEditor(Authentication authentication, UUID organizationId) {
        if (!isSuperAdmin(authentication)) requireAny(authentication, organizationId, Permission.ADS);
    }

    /**
     * Aprova anúncios de fora. O superadmin não entra aqui de propósito, porque a decisão é do local.
     */
    public boolean isAdministrator(Authentication authentication, UUID organizationId) {
        return accessIn(authentication, organizationId).filter(Access::administrator).isPresent();
    }

    public void requireMember(Authentication authentication, UUID organizationId) {
        if (!isSuperAdmin(authentication) && accessIn(authentication, organizationId).isEmpty()) {
            throw new AccessDeniedException("Sem permissão nesta organização.");
        }
    }

    /** Dados que o menu e o seletor de organização usam. Devolve null para superadmin, que vê tudo. */
    public Organization fillContext(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        boolean superAdmin = isSuperAdmin(authentication);
        model.addAttribute("superAdmin", superAdmin);
        if (superAdmin) return null;
        Organization current = resolveCurrentOrg(authentication, request, response);
        model.addAttribute("currentOrg", current);
        model.addAttribute("userOrgs", getAllUserOrganizations(authentication));
        return current;
    }

    public Optional<UUID> getCurrentOrgId(HttpServletRequest request) {
        if (request.getCookies() == null) return Optional.empty();
        return Arrays.stream(request.getCookies())
                .filter(c -> CURRENT_ORG_COOKIE.equals(c.getName()))
                .map(Cookie::getValue)
                .map(v -> {
                    try { return UUID.fromString(v); }
                    catch (IllegalArgumentException e) { return null; }
                })
                .filter(v -> v != null)
                .findFirst();
    }

    public void setCurrentOrgId(HttpServletResponse response, UUID organizationId) {
        Cookie cookie = new Cookie(CURRENT_ORG_COOKIE, organizationId.toString());
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(60 * 60 * 24 * 30);
        response.addCookie(cookie);
    }

    public Organization resolveCurrentOrg(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        List<Organization> orgs = getAllUserOrganizations(authentication);

        if (OrganizationAddress.currentId().isPresent()) {
            return orgs.stream().filter(o -> isHere(o.getId())).findFirst()
                    .orElseThrow(() -> new AccessDeniedException("Esta conta não é desta organização."));
        }
        if (orgs.isEmpty()) {
            throw new NoCompanyException();
        }

        Optional<UUID> cookieOrgId = getCurrentOrgId(request);

        if (cookieOrgId.isPresent()) {
            Optional<Organization> org = orgs.stream()
                    .filter(o -> o.getId().equals(cookieOrgId.get()))
                    .findFirst();
            if (org.isPresent()) return org.get();
        }

        Organization defaultOrg = orgs.get(0);
        setCurrentOrgId(response, defaultOrg.getId());
        return defaultOrg;
    }
}
