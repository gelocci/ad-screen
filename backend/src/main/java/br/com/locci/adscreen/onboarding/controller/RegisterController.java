package br.com.locci.adscreen.onboarding.controller;

import br.com.locci.adscreen.onboarding.dto.RegisterRequest;
import br.com.locci.adscreen.onboarding.service.SignupService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import jakarta.validation.Valid;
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

    public RegisterController(SignupService signupService, PointService pointService) {
        this.signupService = signupService;
        this.pointService = pointService;
    }

    @GetMapping
    public String form(Model model) {
        return page(new RegisterRequest("", "", "", "", 1), null, model);
    }

    @PostMapping
    public String register(@Valid @ModelAttribute RegisterRequest request, BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            var error = binding.getFieldErrors().get(0);
            return page(request, error.isBindingFailure() ? "Escolha de 0 a 100 pontos." : error.getDefaultMessage(), model);
        }
        try {
            signupService.signUp(request);
            return "redirect:/?success=true";
        } catch (IllegalArgumentException e) {
            return page(request, e.getMessage(), model);
        }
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
