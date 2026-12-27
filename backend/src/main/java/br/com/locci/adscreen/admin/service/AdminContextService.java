package br.com.locci.adscreen.admin.service;

import br.com.locci.adscreen.login.NoCompanyException;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import org.springframework.ui.Model;
import org.springframework.security.access.AccessDeniedException;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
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

    /** Todas as da pessoa, para o seletor. */
    public List<Organization> getAllUserOrganizations(Authentication authentication) {
        return organizationAccessService.findOrganizationsByUserEmail(authentication.getName());
    }

    /** As da pessoa que valem aqui: no endereço de uma organização, só ela. */
    public List<Organization> getUserOrganizations(Authentication authentication) {
        return getAllUserOrganizations(authentication).stream().filter(o -> isHere(o.getId())).toList();
    }

    private static boolean isHere(UUID organizationId) {
        return OrganizationAddress.currentId().map(organizationId::equals).orElse(true);
    }

    private Optional<OrganizationUserRole> roleIn(Authentication authentication, UUID organizationId) {
        return isHere(organizationId)
                ? organizationAccessService.findRole(authentication.getName(), organizationId) : Optional.empty();
    }

    /**
     * Superadmin concede qualquer papel. Na própria organização, OWNER concede qualquer papel
     * e ADMIN concede todos menos OWNER. EDITOR e VIEWER não criam usuários.
     */
    public boolean canGrantRole(Authentication authentication, UUID organizationId, OrganizationUserRole role) {
        if (isSuperAdmin(authentication)) return true;
        return roleIn(authentication, organizationId)
                .map(own -> own == OrganizationUserRole.OWNER
                        || (own == OrganizationUserRole.ADMIN && role != OrganizationUserRole.OWNER))
                .orElse(false);
    }

    /** Editar anúncios e a programação das TVs da organização. */
    public boolean canEdit(Authentication authentication, UUID organizationId) {
        return isSuperAdmin(authentication) || hasRole(authentication, organizationId,
                OrganizationUserRole.OWNER, OrganizationUserRole.ADMIN, OrganizationUserRole.EDITOR);
    }

    public void requireEditor(Authentication authentication, UUID organizationId) {
        if (!canEdit(authentication, organizationId)) {
            throw new AccessDeniedException("Sem permissão nesta organização.");
        }
    }

    /**
     * Quem responde pelo local: aprova anúncios de fora e abre a TV para eles.
     * O superadmin não entra aqui de propósito, porque a decisão é do dono do local.
     */
    public boolean isVenueManager(Authentication authentication, UUID organizationId) {
        return hasRole(authentication, organizationId, OrganizationUserRole.OWNER, OrganizationUserRole.ADMIN);
    }

    public void requireVenueManager(Authentication authentication, UUID organizationId) {
        if (!isVenueManager(authentication, organizationId)) {
            throw new AccessDeniedException("Só quem responde pelo local pode fazer isso.");
        }
    }

    public void requireMember(Authentication authentication, UUID organizationId) {
        if (!isSuperAdmin(authentication) && !hasRole(authentication, organizationId, OrganizationUserRole.values())) {
            throw new AccessDeniedException("Sem permissão nesta organização.");
        }
    }

    private boolean hasRole(Authentication authentication, UUID organizationId, OrganizationUserRole... roles) {
        return roleIn(authentication, organizationId)
                .filter(List.of(roles)::contains)
                .isPresent();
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
