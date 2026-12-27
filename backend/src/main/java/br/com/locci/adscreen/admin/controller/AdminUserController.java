package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Controller
@RequestMapping({"/admin/users", "/platform/users"})
public class AdminUserController {

    private final AppUserService appUserService;
    private final OrganizationService organizationService;
    private final OrganizationUserService organizationUserService;
    private final PasswordEncoder passwordEncoder;
    private final AdminContextService adminContextService;
    private final CentralLogin centralLogin;

    public AdminUserController(
            AppUserService appUserService,
            OrganizationService organizationService,
            OrganizationUserService organizationUserService,
            PasswordEncoder passwordEncoder,
            AdminContextService adminContextService,
            CentralLogin centralLogin
    ) {
        this.appUserService = appUserService;
        this.organizationService = organizationService;
        this.organizationUserService = organizationUserService;
        this.passwordEncoder = passwordEncoder;
        this.adminContextService = adminContextService;
        this.centralLogin = centralLogin;
    }

    @GetMapping
    public String list(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        boolean superAdmin = adminContextService.isSuperAdmin(authentication);
        model.addAttribute("superAdmin", superAdmin);

        if (superAdmin) {
            model.addAttribute("users", appUserService.findAll());
            model.addAttribute("links", organizationUserService.findAllByUser());
        } else {
            Organization currentOrg = adminContextService.resolveCurrentOrg(
                    authentication, request, response);
            model.addAttribute("currentOrg", currentOrg);
            model.addAttribute("userOrgs", adminContextService.getAllUserOrganizations(authentication));
            model.addAttribute("users", organizationUserService
                    .findByOrganizationIdFetchUser(currentOrg.getId()).stream()
                    .map(ou -> ou.getUser())
                    .toList());
        }

        return "admin/users/list";
    }

    @GetMapping("/new")
    public String newForm(
            Authentication authentication,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {
        boolean superAdmin = adminContextService.isSuperAdmin(authentication);
        model.addAttribute("superAdmin", superAdmin);
        model.addAttribute("roles", OrganizationUserRole.values());

        if (superAdmin) {
            model.addAttribute("organizations", organizationService.findAll());
        } else {
            Organization currentOrg = adminContextService.resolveCurrentOrg(
                    authentication, request, response);
            model.addAttribute("currentOrg", currentOrg);
            model.addAttribute("userOrgs", adminContextService.getAllUserOrganizations(authentication));
            model.addAttribute("organizations", List.of(currentOrg));
        }

        return "admin/users/form";
    }

    @PostMapping
    public String create(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam(required = false) String password,
            @RequestParam String organizationId,
            @RequestParam OrganizationUserRole role,
            Authentication authentication,
            RedirectAttributes redirectAttributes
    ) {
        if (name == null || name.isBlank()) {
            redirectAttributes.addFlashAttribute("error", "Nome é obrigatório.");
            return "redirect:/admin/users/new";
        }
        if (email == null || email.isBlank() || !email.contains("@")) {
            redirectAttributes.addFlashAttribute("error", "E-mail inválido.");
            return "redirect:/admin/users/new";
        }
        if (!centralLogin.enabled() && (password == null || password.length() < 6)) {
            redirectAttributes.addFlashAttribute("error", "Senha deve ter no mínimo 6 caracteres.");
            return "redirect:/admin/users/new";
        }

        try {
            if (!adminContextService.canGrantRole(authentication, UUID.fromString(organizationId), role)) {
                redirectAttributes.addFlashAttribute("error",
                        "Você não tem permissão para criar este usuário nesta organização.");
                return "redirect:/admin/users/new";
            }
            AppUser user = appUserService.create(
                    AppUser.create(name.strip(), email.strip().toLowerCase(Locale.ROOT),
                            centralLogin.enabled() ? AppUser.LOCKED_PASSWORD : passwordEncoder.encode(password))
            );

            organizationUserService.linkUserToOrganization(
                    UUID.fromString(organizationId),
                    user.getId(),
                    role
            );

            redirectAttributes.addFlashAttribute("success", "Usuário criado com sucesso.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/users/new";
        }
        return "redirect:/admin/users";
    }
}
