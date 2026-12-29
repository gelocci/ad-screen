package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.CheckoutService.Order;
import br.com.locci.adscreen.points.service.CheckoutService.Period;
import br.com.locci.adscreen.points.service.CheckoutService.Quote;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.ScreenMount;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.ScreenService.Payable;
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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/** O caminho de uma TV nova: cadastrar, pagar e ativar pelo QR code. A que já está paga pula o pagamento. Quem sai no meio continua pela lista de TVs. */
@Controller
@RequestMapping("/admin/screens")
public class NewScreenController {

    private static final String REFUSED = "O cartão foi recusado. Use outro cartão ou Pix.";
    private static final String PLATFORM = "redirect:/platform/screens";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("America/Sao_Paulo"));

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
            // as TVs de uma loja costumam ficar no mesmo endereço
            List<Screen> others = screenService.findByOrganizationId(org.getId());
            Screen located = others.stream().filter(s -> s.getAddress() != null).findFirst()
                    .or(() -> others.stream().filter(s -> s.getCity() != null).findFirst()).orElse(null);
            model.addAttribute("typed", new ScreenRegistration(null, null, located == null ? null : located.getCity(), null, null,
                    ScreenMount.LYING, located == null ? null : located.getAddress()));
        }
        model.addAttribute("together", screenService.drafts(org.getId()).stream()
                .filter(s -> together != null && together.contains(s.getId())).toList());
        return "admin/screens/new";
    }

    /** Segue para o pagamento. Com slot, a vaga já está paga e segue para o QR code. */
    @PostMapping("/new")
    public String register(@RequestParam UUID organizationId, @RequestParam String name,
                           @RequestParam(required = false) String place, @RequestParam(required = false) String city,
                           @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime opensAt,
                           @RequestParam(required = false) @DateTimeFormat(pattern = "HH:mm") LocalTime closesAt,
                           @RequestParam(defaultValue = "LYING") ScreenMount mount, @RequestParam(required = false) String address,
                           @RequestParam(name = "screens", required = false) Set<UUID> earlier,
                           @RequestParam(required = false) Integer slot,
                           Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.SCREENS);
        Set<UUID> together = earlier == null ? new LinkedHashSet<>() : new LinkedHashSet<>(earlier);
        ScreenRegistration typed = new ScreenRegistration(name, place, city, opensAt, closesAt, mount, address);
        try {
            if (slot != null) {
                Screen screen = screenService.enrollPaid(organizationId, slot, typed);
                flash.addAttribute("screens", screen.getId());
                return "redirect:/admin/screens/connect";
            }
            Screen screen = screenService.enroll(organizationId, typed);
            together.add(screen.getId());
            flash.addAttribute("screens", together.toArray());
            return "redirect:/admin/screens/activate";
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

    /** chosen: as TVs que já vêm marcadas. Sem nenhuma, vêm todas. Se elas já têm um Pix esperando, abre o Pix; change: quer pagar de outro jeito; card: com cartão. */
    @GetMapping("/activate")
    public String choose(@RequestParam(name = "screens", required = false) Set<UUID> chosen,
                         @RequestParam(defaultValue = "false") boolean change,
                         @RequestParam(defaultValue = "false") boolean card, Authentication auth,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = fill(auth, request, response, model, Permission.SCREENS, Permission.POINTS);
        if (org == null) {
            return PLATFORM;
        }
        boolean canContract = context.can(auth, org.getId(), Permission.POINTS);
        if (canContract && !change && chosen != null && !chosen.isEmpty()) {
            Optional<UUID> pix = checkoutService.waitingPix(org.getId(), chosen);
            if (pix.isPresent()) {
                return "redirect:/admin/screens/pay/" + pix.get();
            }
        }
        List<Payable> payable = screenService.payable(org.getId(), chosen == null ? Set.of() : chosen);
        if (payable.isEmpty()) {
            return "redirect:/admin/screens";
        }
        Set<UUID> marked = payable.stream().map(p -> p.screen().getId()).collect(Collectors.toCollection(HashSet::new));
        if (chosen != null && !Collections.disjoint(marked, chosen)) {
            marked.retainAll(chosen);
        }
        Quote quote = checkoutService.quote(org.getId(), payable.size());
        model.addAttribute("payable", payable);
        model.addAttribute("marked", marked);
        model.addAttribute("quote", quote);
        model.addAttribute("seen", checkoutService.version(org.getId()));
        // a que já tem prazo soma o tempo novo ao que falta
        model.addAttribute("untils", payable.stream().filter(p -> p.term() != null).collect(Collectors.toMap(p -> p.screen().getId(),
                p -> quote.periods().stream().collect(Collectors.toMap(Period::months, m -> p.term().renewedUntil(m.months()).format(DATE))))));
        boolean administrator = context.isAdministrator(auth, org.getId());
        model.addAttribute("administrator", administrator);
        model.addAttribute("canRegister", context.can(auth, org.getId(), Permission.SCREENS));
        model.addAttribute("canContract", canContract);
        model.addAttribute("demonstration", checkoutService.isDemonstration());
        Optional<PaymentCard> companyCard = checkoutService.companyCard(org.getId());
        model.addAttribute("companyCard", companyCard.isPresent());
        // o que vem marcado
        model.addAttribute("payWith", !card && checkoutService.isPixInUse(org.getId()) ? CheckoutService.PIX
                : companyCard.map(c -> administrator ? c.getId().toString() : CheckoutService.COMPANY_CARD)
                .orElse(administrator ? CheckoutService.NEW_CARD : CheckoutService.PIX));
        if (administrator) {
            model.addAttribute("cards", checkoutService.cards(org.getId()));
        }
        return "admin/screens/activate";
    }

    @PostMapping("/activate")
    public String activate(@RequestParam UUID organizationId, @RequestParam int points,
                           @RequestParam(name = "screens", required = false) Set<UUID> chosen,
                           @RequestParam(required = false) Integer months,
                           @RequestParam(required = false) String payment,
                           @RequestParam(required = false) String seen, @RequestParam(defaultValue = "false") boolean automatic,
                           Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.SCREENS, Permission.POINTS);
        Set<UUID> screens = chosen == null ? Set.of() : chosen;
        PointRequest order;
        try {
            order = checkoutService.order(organizationId, auth.getName(), context.isAdministrator(auth, organizationId),
                    new Order(points, seen, screens, months, payment, automatic));
        } catch (IllegalArgumentException e) {
            return payAnotherWay(screens, e.getMessage(), flash);
        }
        if (order.isApproved()) {
            return paid(organizationId, screens, flash);
        }
        if (order.isDeclined()) {
            return payAnotherWay(screens, REFUSED, flash);
        }
        return "redirect:" + (order.getPixCode() == null ? checkoutService.cardPage(order) : "/admin/screens/pay/" + order.getId());
    }

    /** O Pix. O cartão novo também volta para cá quando a pessoa sai da página do serviço. */
    @GetMapping("/pay/{id}")
    public String pay(@PathVariable UUID id, Authentication auth, HttpServletRequest request, HttpServletResponse response,
                      Model model, RedirectAttributes flash) {
        Organization org = fill(auth, request, response, model, Permission.POINTS);
        if (org == null) {
            return PLATFORM;
        }
        PointRequest order = checkoutService.find(org.getId(), id).orElse(null);
        if (order == null) {
            return "redirect:/admin/screens";
        }
        if (checkoutService.isSettled(order)) {
            return paid(org.getId(), order.getScreens(), flash);
        }
        if (order.getPixCode() == null) {
            return payAnotherWay(order.getScreens(), order.isDeclined() ? REFUSED : null, flash);
        }
        model.addAttribute("order", order);
        model.addAttribute("administrator", context.isAdministrator(auth, org.getId()));
        model.addAttribute("companyCard", checkoutService.companyCard(org.getId()).isPresent());
        model.addAttribute("what", (order.getQuantity() == 1 ? "1 TV por " : order.getQuantity() + " TVs por ") + PeriodDiscounts.label(order.getMonths()));
        model.addAttribute("total", Money.format(order.getAddedCents()));
        model.addAttribute("until", checkoutService.until(order));
        model.addAttribute("validUntil", TIME.format(order.getExpiresAt()));
        model.addAttribute("qr", QrCode.of(order.getPixCode()));
        model.addAttribute("demonstration", checkoutService.isDemonstration());
        return "admin/screens/pix";
    }

    /** A página pergunta enquanto espera, e recarrega quando muda. */
    @GetMapping("/pay/{id}/waiting")
    @ResponseBody
    public boolean waiting(@PathVariable UUID id, @RequestParam UUID organizationId, Authentication auth) {
        context.requireAny(auth, organizationId, Permission.POINTS);
        return checkoutService.find(organizationId, id).filter(PointRequest::isWaiting).isPresent();
    }

    /** Outro código para um Pix que venceu. */
    @PostMapping("/pay/{id}/again")
    public String payAgain(@PathVariable UUID id, @RequestParam UUID organizationId, Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.POINTS);
        try {
            return "redirect:/admin/screens/pay/" + checkoutService.anotherPix(organizationId, auth.getName(),
                    context.isAdministrator(auth, organizationId), id).getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/screens";
        }
    }

    private static String payAnotherWay(Set<UUID> screens, String error, RedirectAttributes flash) {
        if (error != null) {
            flash.addFlashAttribute("error", error);
        }
        flash.addAttribute("screens", screens.toArray());
        flash.addAttribute("change", true);
        return "redirect:/admin/screens/activate";
    }

    /** Segue para o QR code das TVs sem aparelho. */
    private String paid(UUID organizationId, Set<UUID> screens, RedirectAttributes flash) {
        if (screenService.findByOrganizationId(organizationId).stream().noneMatch(s -> screens.contains(s.getId()) && s.isAwaitingDevice())) {
            flash.addFlashAttribute("success", screens.size() == 1 ? "TV paga." : "TVs pagas.");
            return "redirect:/admin/screens"; // os aparelhos já estão ligados
        }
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
                .filter(s -> s.isAwaitingDevice() && !screenService.isExpired(s.getId())).sorted(Comparator.comparing(Screen::getNumber)).toList();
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
