package br.com.locci.adscreen.onboarding.controller;

import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.onboarding.dto.CompanyRequest;
import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.onboarding.service.SignupService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

/** Ponto de entrada do self-service. */
@Controller
@RequestMapping("/register")
public class RegisterController {

    private final SignupService signupService;
    private final PointService pointService;
    private final CentralLogin centralLogin;

    public RegisterController(SignupService signupService, PointService pointService, CentralLogin centralLogin) {
        this.signupService = signupService;
        this.pointService = pointService;
        this.centralLogin = centralLogin;
    }

    /** Com o login central a conta vem antes: quem chega sem ela passa pela tela de criar conta e volta. */
    @GetMapping
    public String form(Authentication person, Model model) {
        if (centralLogin.enabled() && person == null) {
            return "redirect:/login/start?new=1&redirect=/register";
        }
        return page(new RegisterRequest("", "", "", "", 1), null, model);
    }

    @PostMapping
    public String register(@Valid @ModelAttribute RegisterRequest request, BindingResult binding, Model model) {
        if (centralLogin.enabled()) {
            return "redirect:/register";
        }
        if (binding.hasErrors()) {
            return page(request, message(binding), model);
        }
        try {
            signupService.signUp(request);
            return "redirect:/login?success=true";
        } catch (IllegalArgumentException e) {
            return page(request, e.getMessage(), model);
        }
    }

    @PostMapping("/company")
    public String registerCompany(@Valid @ModelAttribute CompanyRequest request, BindingResult binding,
                                  Authentication person, Model model) {
        var typed = new RegisterRequest(request.organizationName(), "", "", "", request.points());
        if (binding.hasErrors()) {
            return page(typed, message(binding), model);
        }
        try {
            signupService.signUp(request, person.getName());
            return "redirect:/admin/screens/new";
        } catch (IllegalArgumentException e) {
            return page(typed, e.getMessage(), model);
        }
    }

    private static String message(BindingResult binding) {
        var error = binding.getFieldErrors().get(0);
        return error.isBindingFailure() ? "Escolha de 0 a 100 pontos." : error.getDefaultMessage();
    }

    private String page(RegisterRequest request, String error, Model model) {
        var pricing = pointService.pricing();
        model.addAttribute("request", request);
        model.addAttribute("error", error);
        model.addAttribute("pricing", pricing);
        model.addAttribute("pointPrice", Money.format(pricing.getMonthlyCents()));
        return "onboarding/register";
    }
}
