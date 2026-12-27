package br.com.locci.adscreen.agenda;

import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** Aniversariantes que passam nas TVs da empresa. */
@Controller
@RequestMapping({"/admin/birthdays", "/platform/birthdays"})
public class AgendaController {

    private final AgendaService agendaService;
    private final AdService adService;
    private final AdminContextService context;
    private final OrganizationService organizationService;

    public AgendaController(AgendaService agendaService, AdService adService, AdminContextService context,
                            OrganizationService organizationService) {
        this.agendaService = agendaService;
        this.adService = adService;
        this.context = context;
        this.organizationService = organizationService;
    }

    /** O superadmin escolhe o cliente em organizationId. Para os outros, vale o estabelecimento do menu. */
    @GetMapping
    public String show(@RequestParam(required = false) UUID organizationId, Authentication auth,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            List<Organization> all = organizationService.findAll();
            model.addAttribute("organizations", all);
            org = all.stream().filter(o -> o.getId().equals(organizationId)).findFirst()
                    .orElse(all.size() == 1 ? all.getFirst() : null);
        }
        if (org != null) {
            model.addAttribute("organization", org);
            model.addAttribute("canEdit", context.canEdit(auth, org.getId()));
            model.addAttribute("hasAd", adService.has(org.getId(), AdFormat.BIRTHDAYS));
            model.addAttribute("birthdays", agendaService.birthdaysOf(org.getId()));
        }
        return "admin/birthdays";
    }

    @PostMapping
    public String addBirthdays(@RequestParam UUID organizationId, @RequestParam String people,
                               Authentication auth, RedirectAttributes flash) {
        context.requireEditor(auth, organizationId);
        try {
            int added = agendaService.addBirthdays(organizationId, people);
            flash.addFlashAttribute("success", added == 0 ? "Ninguém novo: essas pessoas já estavam na lista."
                    : added == 1 ? "1 pessoa adicionada." : added + " pessoas adicionadas.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("typedPeople", people);
        }
        return back(organizationId);
    }

    @PostMapping("/{id}/delete")
    public String deleteBirthday(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        UUID organizationId = agendaService.findBirthday(id).getOrganizationId();
        context.requireEditor(auth, organizationId);
        agendaService.deleteBirthday(id);
        flash.addFlashAttribute("success", "Pessoa tirada da lista.");
        return back(organizationId);
    }

    private static String back(UUID organizationId) {
        return "redirect:/admin/birthdays?organizationId=" + organizationId;
    }
}
