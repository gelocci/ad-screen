package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;

/** "Onde você quer entrar?", para quem está em mais de uma organização ou abriu o endereço de uma que não é sua. */
@Controller
class ChooseOrganizationController {

    public record Choice(String name, String slug, String url) {
    }

    private final OrganizationAddress address;
    private final AdminContextService context;

    ChooseOrganizationController(OrganizationAddress address, AdminContextService context) {
        this.address = address;
        this.context = context;
    }

    /** page é a página do painel que a pessoa tinha pedido. */
    @GetMapping("/choose")
    String choose(@RequestParam(defaultValue = "/") String page, Authentication person, Model model) {
        List<Organization> organizations = context.getAllUserOrganizations(person);
        boolean platform = context.isSuperAdmin(person);
        if (platform && (!address.enabled() || organizations.isEmpty())) return "redirect:/platform";
        if (!platform && (!address.enabled() || organizations.size() < 2)) return "redirect:/admin";
        model.addAttribute("platform", platform);
        // o endereço vem sempre antes, então a barra no começo garante que a pessoa não sai do site
        return page(person, page.startsWith("/") ? page : "/", null, model);
    }

    private String page(Authentication person, String page, String refused, Model model) {
        model.addAttribute("choices", context.getAllUserOrganizations(person).stream()
                .map(o -> new Choice(o.getName(), o.getSlug(), address.of(o) + page)).toList());
        model.addAttribute("domain", address.domain());
        model.addAttribute("refused", refused);
        model.addAttribute("main", address.main());
        return "onboarding/choose";
    }

    @ControllerAdvice
    static class Refusal {

        private final ChooseOrganizationController controller;

        Refusal(ChooseOrganizationController controller) {
            this.controller = controller;
        }

        @ExceptionHandler(NotMemberException.class)
        @ResponseStatus(HttpStatus.FORBIDDEN)
        String notMember(HttpServletRequest request, Authentication person, Model model) {
            return controller.page(person, "/", request.getServerName(), model);
        }
    }
}
