package br.com.locci.adscreen.onboarding.controller;

import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.service.InviteService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Controller
@RequestMapping("/invite")
public class InviteController {

    private final InviteService inviteService;

    public InviteController(InviteService inviteService) {
        this.inviteService = inviteService;
    }

    @GetMapping
    public String form(@RequestParam(required = false) String token, HttpServletResponse response, Model model) {
        // o token está no endereço: não deixa que ele vá para outros sites
        response.setHeader("Referrer-Policy", "no-referrer");
        Optional<AppUser> user = inviteService.find(token);
        model.addAttribute("valid", user.isPresent());
        user.ifPresent(u -> {
            model.addAttribute("token", token);
            model.addAttribute("name", u.getName());
            model.addAttribute("email", u.getEmail());
            model.addAttribute("minPassword", InviteService.MIN_PASSWORD);
        });
        return "onboarding/invite";
    }

    @PostMapping
    public String accept(@RequestParam String token, @RequestParam String password,
                         HttpServletResponse response, Model model) {
        try {
            inviteService.accept(token, password);
            return "redirect:/login?password=created";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return form(token, response, model);
        }
    }
}
