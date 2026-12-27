package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.Permission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalTime;
import java.util.*;

/** O caminho de uma TV nova: cadastrar, pagar e ativar pelo QR code. A que já está paga pula o pagamento. Quem sai no meio continua pela lista de TVs. */
@Controller
@RequestMapping("/admin/screens")
public class NewScreenController {

    private static final String PLATFORM = "redirect:/platform/screens";

    private final AdminContextService context;
    private final ScreenService screenService;
    private final CheckoutService checkoutService;
    private final OrganizationAddress address;

    public NewScreenController(AdminContextService context, ScreenService screenService, CheckoutService checkoutService,
                               OrganizationAddress address) {
        this.context = context;
        this.screenService = screenService;
        this.checkoutService = checkoutService;
        this.address = address;
    }

    /** together: as TVs deste mesmo cadastro, que vão juntas para o pagamento. slot: o número da vaga já paga que esta TV vai ocupar. */
    @GetMapping("/new")
    public String form(@RequestParam(required = false) Integer slot, @RequestParam(name = "screens", required = false) Set<UUID> together, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = fill(auth, request, response, model, Permission.SCREENS);
        if (org == null) {
            return PLATFORM;
        }
        if (slot != null && screenService.freePoints(org.getId()) == 0) {
            return "redirect:/admin/screens"; // a vaga foi ocupada
        }
        model.addAttribute("slot", slot);
        if (!model.containsAttribute("typed")) {
            // as TVs de uma loja costumam ficar na mesma cidade
            String city = screenService.findByOrganizationId(org.getId()).stream()
                    .map(Screen::getCity).filter(Objects::nonNull).findFirst().orElse(null);
            model.addAttribute("typed", new ScreenRegistration(null, null, city, null, null));
        }
        model.addAttribute("together", screenService.drafts(org.getId()).stream()
                .filter(s -> together != null && together.contains(s.getId())).toList());
        return "admin/screens/new";
    }

    /** then: "pay", "another" ou "list". Com slot, "pay" vai direto ao QR code. */
    @PostMapping("/new")
    public String register(@RequestParam UUID organizationId, @RequestParam String name,
                           @RequestParam(required = false) String place, @RequestParam(required = false) String city,
                           @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime opensAt,
                           @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime closesAt,
                           @RequestParam(defaultValue = "pay") String then,
                           @RequestParam(name = "screens", required = false) Set<UUID> earlier,
                           @RequestParam(required = false) Integer slot,
                           Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.SCREENS);
        Set<UUID> together = earlier == null ? new LinkedHashSet<>() : new LinkedHashSet<>(earlier);
        ScreenRegistration typed = new ScreenRegistration(name, place, city, opensAt, closesAt);
        try {
            if (slot != null) {
                Screen screen = screenService.enrollPaid(organizationId, slot, typed);
                if (then.equals("list")) {
                    flash.addFlashAttribute("success", screen.getName() + " foi salva.");
                    return "redirect:/admin/screens";
                }
                flash.addAttribute("screens", screen.getId());
                return "redirect:/admin/screens/connect";
            }
            Screen screen = screenService.enroll(organizationId, typed);
            if (then.equals("list")) {
                flash.addFlashAttribute("success", screen.getName() + " foi salva. Pague quando quiser para ativar.");
                return "redirect:/admin/screens";
            }
            together.add(screen.getId());
            flash.addAttribute("screens", together.toArray());
            if (!then.equals("another")) {
                return "redirect:/admin/screens/activate";
            }
            flash.addFlashAttribute("success", screen.getName() + " foi salva. Pode cadastrar a próxima.");
            return "redirect:/admin/screens/new";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("typed", typed);
            flash.addAttribute("screens", together.toArray());
            if (slot != null) {
                flash.addAttribute("slot", slot);
            }
            return "redirect:/admin/screens/new";
        }
    }

    /** chosen: as TVs que já vêm marcadas. Sem nenhuma, vêm todas. */
    @GetMapping("/activate")
    public String choose(@RequestParam(name = "screens", required = false) Set<UUID> chosen, Authentication auth,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = fill(auth, request, response, model, Permission.SCREENS, Permission.POINTS);
        if (org == null) {
            return PLATFORM;
        }
        List<Screen> drafts = screenService.drafts(org.getId());
        if (drafts.isEmpty()) {
            return "redirect:/admin/screens";
        }
        Set<UUID> marked = new HashSet<>(drafts.stream().map(Screen::getId).toList());
        if (chosen != null && !Collections.disjoint(marked, chosen)) {
            marked.retainAll(chosen);
        }
        model.addAttribute("drafts", drafts);
        model.addAttribute("marked", marked);
        model.addAttribute("quote", checkoutService.quote(org.getId(), drafts.size()));
        boolean administrator = context.isAdministrator(auth, org.getId());
        model.addAttribute("administrator", administrator);
        model.addAttribute("canContract", context.can(auth, org.getId(), Permission.POINTS));
        model.addAttribute("companyCard", checkoutService.companyCard(org.getId()).isPresent());
        model.addAttribute("pixInUse", checkoutService.isPixInUse(org.getId()));
        if (administrator) {
            model.addAttribute("cards", checkoutService.cards(org.getId()));
            model.addAttribute("samples", checkoutService.samples(org.getId()));
        }
        return "admin/screens/activate";
    }

    @PostMapping("/activate")
    public String activate(@RequestParam UUID organizationId, @RequestParam int points,
                           @RequestParam(name = "screens", required = false) Set<UUID> chosen,
                           @RequestParam(required = false) Integer months,
                           @RequestParam(required = false) String payment, @RequestParam(required = false) Sample sample,
                           Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.SCREENS, Permission.POINTS);
        Set<UUID> screens = chosen == null ? Set.of() : chosen;
        try {
            checkoutService.activate(organizationId, auth.getName(), context.isAdministrator(auth, organizationId), points, screens, months, payment, sample);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addAttribute("screens", screens.toArray());
            return "redirect:/admin/screens/activate";
        }
        flash.addFlashAttribute("activated", screens.size());
        flash.addAttribute("screens", screens.toArray());
        return "redirect:/admin/screens/connect";
    }

    /** Como ligar os aparelhos das TVs pagas. chosen: só estas. */
    @GetMapping("/connect")
    public String connect(@RequestParam(name = "screens", required = false) Set<UUID> chosen, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = fill(auth, request, response, model, Permission.SCREENS, Permission.POINTS);
        if (org == null) {
            return PLATFORM;
        }
        List<Screen> waiting = screenService.findByOrganizationIdAndStatus(org.getId(), ScreenStatus.ACTIVE).stream()
                .filter(Screen::isAwaitingDevice).sorted(Comparator.comparing(Screen::getNumber)).toList();
        if (waiting.isEmpty()) {
            return "redirect:/admin/screens";
        }
        if (chosen != null) {
            waiting = waiting.stream().filter(s -> chosen.contains(s.getId())).toList();
            if (waiting.isEmpty()) {
                return "redirect:/admin/screens";
            }
        }
        model.addAttribute("waiting", waiting);
        model.addAttribute("activateUrl", address.main() + "/activate");
        return "admin/screens/connect";
    }

    /** Nulo para quem administra o AdScreen. */
    private Organization fill(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model,
                              Permission... permissions) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org != null) {
            context.requireAny(auth, org.getId(), permissions);
        }
        return org;
    }
}
