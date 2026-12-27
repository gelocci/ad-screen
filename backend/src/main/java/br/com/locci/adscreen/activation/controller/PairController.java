package br.com.locci.adscreen.activation.controller;

import br.com.locci.adscreen.activation.entity.ActivationSession;
import br.com.locci.adscreen.activation.entity.ActivationSessionStatus;
import br.com.locci.adscreen.activation.service.PairingService;
import br.com.locci.adscreen.activation.service.PairingService.Answer;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.organization.dto.OrganizationOptionResponse;
import br.com.locci.adscreen.organization.entity.Organization;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Controller
public class PairController {

    private final PairingService pairingService;

    public PairController(PairingService pairingService) {
        this.pairingService = pairingService;
    }

    @GetMapping("/pair")
    public String pair(@RequestParam(required = false) String token,
                       Authentication auth,
                       Model model) {

        model.addAttribute("activationToken", token);
        model.addAttribute("pageTitle", "Ativar TV");

        try {
            ActivationSession session = pairingService.getSession(token);
            session = pairingService.expireIfNeeded(session);

            List<Organization> orgs = pairingService.getUserOrganizations(auth.getName());

            return render(model, session, orgs);

        } catch (Exception e) {
            model.addAttribute("error", e.getMessage());
            return "pair/pair";
        }
    }

    @PostMapping("/pair/confirm")
    public String confirm(@RequestParam String token,
                          @RequestParam(required = false) UUID organizationId,
                          @RequestParam(required = false) UUID replaces,
                          @RequestParam(required = false) String screenName,
                          @RequestParam(required = false) String place,
                          @RequestParam(required = false) String city,
                          Authentication auth,
                          Model model) {

        model.addAttribute("activationToken", token);
        model.addAttribute("pageTitle", "Ativar TV");

        try {
            ActivationSession session = pairingService.getSession(token);
            session = pairingService.expireIfNeeded(session);

            List<Organization> orgs = pairingService.getUserOrganizations(auth.getName());

            Answer answer = new Answer(organizationId, replaces, screenName, place, city);
            model.addAttribute("answer", answer);
            try {
                boolean awaited = replaces != null && pairingService.replaceable(orgs).stream()
                        .anyMatch(s -> s.getId().equals(replaces) && s.isAwaitingDevice());
                session = pairingService.confirm(token, answer, orgs);
                model.addAttribute("success", replaces == null || awaited ? "Pronto! A TV começa sozinha em alguns segundos."
                        : "Pronto! Os anúncios continuam neste aparelho em alguns segundos.");
            } catch (IllegalArgumentException e) {
                // nada foi gravado: o formulário volta com o que a pessoa digitou
                model.addAttribute("error", e.getMessage());
            }
            return render(model, session, orgs);

        } catch (Exception e) {
            model.addAttribute("error", e.getMessage());
            return "pair/pair";
        }
    }

    private String render(Model model,
                          ActivationSession session,
                          List<Organization> orgs) {

        model.addAttribute("pageTitle", "Ativar TV");
        model.addAttribute("status", session.getStatus().name());
        model.addAttribute("activationCode", session.getActivationCode());
        model.addAttribute("expiresAt", session.getExpiresAt());
        model.addAttribute("confirmed", session.getStatus() == ActivationSessionStatus.CONFIRMED);

        List<OrganizationOptionResponse> options = orgs.stream()
                .map(o -> new OrganizationOptionResponse(o.getId(), o.getName()))
                .toList();

        model.addAttribute("organizations", options);
        List<Screen> replaceable = pairingService.replaceable(orgs);
        model.addAttribute("replaceable", replaceable);
        model.addAttribute("drafts", pairingService.drafts(orgs));
        // as TVs de uma loja costumam ficar na mesma cidade
        model.addAttribute("usualCity", orgs.size() > 1 ? null
                : replaceable.stream().map(Screen::getCity).filter(Objects::nonNull).findFirst().orElse(null));

        if (session.getStatus() == ActivationSessionStatus.EXPIRED
                && model.getAttribute("error") == null) {
            model.addAttribute("error", "Este código venceu. Leia o QR code que está agora na TV.");
        }

        if (session.getStatus() == ActivationSessionStatus.CONFIRMED
                && model.getAttribute("success") == null) {
            model.addAttribute("success", "Esta TV já foi ativada.");
        }

        return "pair/pair";
    }
}
