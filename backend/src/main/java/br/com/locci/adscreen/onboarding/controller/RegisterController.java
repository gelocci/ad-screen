package br.com.locci.adscreen.onboarding.controller;

import br.com.locci.adscreen.auth.service.SessionStarter;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.onboarding.dto.CompanyRequest;
import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.onboarding.service.AccountExistsException;
import br.com.locci.adscreen.onboarding.service.SignupService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.organization.service.OrganizationService.AddressCheck;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Locale;

/** Ponto de entrada do self-service. */
@Controller
@RequestMapping("/register")
public class RegisterController {

    private final SignupService signupService;
    private final OrganizationService organizationService;
    private final OrganizationAddress address;
    private final CentralLogin centralLogin;
    private final SessionStarter session;

    public RegisterController(SignupService signupService, OrganizationService organizationService,
                              OrganizationAddress address, CentralLogin centralLogin, SessionStarter session) {
        this.signupService = signupService;
        this.organizationService = organizationService;
        this.address = address;
        this.centralLogin = centralLogin;
        this.session = session;
    }

    /** Com o login central a conta vem antes: quem chega sem ela passa pela tela de criar conta e volta. */
    @GetMapping
    public String form(Authentication person, Model model) {
        if (centralLogin.enabled() && person == null) {
            return "redirect:/login/start?new=1&redirect=/register";
        }
        return page(new RegisterRequest("", "", "", "", ""), null, model);
    }

    /** A tela pergunta enquanto a pessoa digita. text é o nome da empresa ou o endereço que ela escreveu. */
    @GetMapping("/address")
    @ResponseBody
    public AddressCheck address(@RequestParam String text) {
        return organizationService.checkAddress(text);
    }

    @PostMapping
    public String register(@Valid @ModelAttribute RegisterRequest request, BindingResult binding, Model model,
                           HttpServletRequest http, HttpServletResponse response, RedirectAttributes flash) {
        if (centralLogin.enabled()) {
            return "redirect:/register";
        }
        if (binding.hasErrors()) {
            return page(request, message(binding), model);
        }
        try {
            requireAddress(request.address());
            Organization organization = signupService.signUp(request);
            session.start(request.email().strip().toLowerCase(Locale.ROOT), http, response);
            return finish(organization, "/admin", flash);
        } catch (AccountExistsException e) {
            model.addAttribute("hasAccount", true);
            return page(request, e.getMessage(), model);
        } catch (IllegalArgumentException e) {
            return page(request, e.getMessage(), model);
        }
    }

    @PostMapping("/company")
    public String registerCompany(@Valid @ModelAttribute CompanyRequest request, BindingResult binding,
                                  Authentication person, Model model, RedirectAttributes flash) {
        var typed = new RegisterRequest(request.organizationName(), "", "", "", request.address());
        if (binding.hasErrors()) {
            return page(typed, message(binding), model);
        }
        try {
            requireAddress(request.address());
            return finish(signupService.signUp(request, person.getName()), "/admin/screens/new", flash);
        } catch (IllegalArgumentException e) {
            return page(typed, e.getMessage(), model);
        }
    }

    /** O endereço de novo, para a pessoa guardar. Só aparece logo depois do cadastro. */
    @GetMapping("/done")
    public String done(Model model) {
        return model.containsAttribute("panelUrl") ? "onboarding/done" : "redirect:/admin";
    }

    /** panel é para onde ir enquanto não há um endereço por organização. */
    private String finish(Organization organization, String panel, RedirectAttributes flash) {
        if (!address.enabled()) return "redirect:" + panel;
        flash.addFlashAttribute("company", organization.getName());
        flash.addFlashAttribute("slug", organization.getSlug());
        flash.addFlashAttribute("domain", address.domain());
        flash.addFlashAttribute("panelUrl", address.of(organization) + "/");
        return "redirect:/register/done";
    }

    /** Sem ele o nome sairia com um final aleatório, que a pessoa não escolheu. */
    private void requireAddress(String typed) {
        if (address.enabled() && (typed == null || typed.isBlank())) {
            throw new IllegalArgumentException("Falta o endereço do painel. Escreva um para continuar.");
        }
    }

    private static String message(BindingResult binding) {
        return binding.getFieldErrors().get(0).getDefaultMessage();
    }

    private String page(RegisterRequest request, String error, Model model) {
        model.addAttribute("request", request);
        model.addAttribute("error", error);
        model.addAttribute("domain", address.domain());
        return "onboarding/register";
    }
}
