package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.PlatformService;
import br.com.locci.adscreen.admin.service.PlatformService.People;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Todas as contas, para quem administra o AdScreen. O menu Usuários das organizações é o TeamController. */
@Controller
@RequestMapping("/platform/users")
public class AdminUserController {

    private final AppUserService appUserService;
    private final OrganizationService organizationService;
    private final OrganizationUserService organizationUserService;
    private final PasswordEncoder passwordEncoder;
    private final CentralLogin centralLogin;
    private final PlatformService platformService;

    public AdminUserController(
            AppUserService appUserService,
            OrganizationService organizationService,
            OrganizationUserService organizationUserService,
            PasswordEncoder passwordEncoder,
            CentralLogin centralLogin,
            PlatformService platformService
    ) {
        this.platformService = platformService;
        this.appUserService = appUserService;
        this.organizationService = organizationService;
        this.organizationUserService = organizationUserService;
        this.passwordEncoder = passwordEncoder;
        this.centralLogin = centralLogin;
    }

    @ModelAttribute("superAdmin")
    public boolean superAdmin() {
        return true;
    }

    @GetMapping
    public String list(@RequestParam(required = false) UUID organizationId, Model model) {
        List<People> all = platformService.people();
        model.addAttribute("groups", organizationId == null ? all : all.stream()
                .filter(g -> g.organization() != null && g.organization().getId().equals(organizationId)).toList());
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("organizationId", organizationId);
        return "admin/users/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("organizations", organizationService.findAll());
        return "admin/users/form";
    }

    @PostMapping
    public String create(
            @RequestParam String name,
            @RequestParam String email,
            @RequestParam(required = false) String password,
            @RequestParam String organizationId,
            @RequestParam(defaultValue = "false") boolean administrator,
            RedirectAttributes redirectAttributes
    ) {
        if (name == null || name.isBlank()) {
            redirectAttributes.addFlashAttribute("error", "Nome é obrigatório.");
            return "redirect:/platform/users/new";
        }
        if (email == null || email.isBlank() || !email.contains("@")) {
            redirectAttributes.addFlashAttribute("error", "E-mail inválido.");
            return "redirect:/platform/users/new";
        }
        if (!centralLogin.enabled() && (password == null || password.length() < 6)) {
            redirectAttributes.addFlashAttribute("error", "Senha deve ter no mínimo 6 caracteres.");
            return "redirect:/platform/users/new";
        }

        try {
            AppUser user = appUserService.create(
                    AppUser.create(name.strip(), email.strip().toLowerCase(Locale.ROOT),
                            centralLogin.enabled() ? AppUser.LOCKED_PASSWORD : passwordEncoder.encode(password))
            );

            organizationUserService.linkUserToOrganization(
                    UUID.fromString(organizationId),
                    user.getId(),
                    administrator ? OrganizationUserRole.OWNER : OrganizationUserRole.EDITOR
            );

            redirectAttributes.addFlashAttribute("success", "Usuário criado com sucesso.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/platform/users/new";
        }
        return "redirect:/platform/users";
    }
}
