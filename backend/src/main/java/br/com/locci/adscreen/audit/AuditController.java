package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.audit.AuditLog.Filter;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Só quem administra o AdScreen entra em /platform. */
@Controller
public class AuditController {

    private static final List<Integer> PERIODS = List.of(7, 30, 365);

    private final AuditLog log;
    private final OrganizationRepository organizations;

    public AuditController(AuditLog log, OrganizationRepository organizations) {
        this.log = log;
        this.organizations = organizations;
    }

    @GetMapping("/platform/audit")
    public String list(@RequestParam(required = false) UUID organizationId, @RequestParam(required = false) String who,
                       @RequestParam(defaultValue = "7") int days, @RequestParam(required = false) AuditKind show,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        int period = PERIODS.contains(days) ? days : PERIODS.getFirst();
        String person = who == null || who.isBlank() ? null : who;
        model.addAttribute("superAdmin", true);
        model.addAttribute("organizations", organizations.findAllByOrderByName());
        model.addAttribute("organizationId", organizationId);
        model.addAttribute("people", log.people(period));
        model.addAttribute("who", person);
        model.addAttribute("days", period);
        model.addAttribute("show", show);
        model.addAttribute("kinds", Arrays.stream(AuditKind.values()).filter(k -> k.getLabel() != null).toList());
        model.addAttribute("page", Math.max(0, page));
        model.addAttribute("log", log.page(new Filter(organizationId, person, period, show), Math.max(0, page)));
        return "admin/audit";
    }
}
