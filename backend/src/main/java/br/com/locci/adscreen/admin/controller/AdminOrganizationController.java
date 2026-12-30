package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.PlatformService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.controller.PriceExample;
import br.com.locci.adscreen.points.entity.OrganizationPricing;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.user.service.InviteService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Collectors;

/** As organizações, vistas por quem administra o AdScreen. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/platform/organizations")
public class AdminOrganizationController {

    private final OrganizationService organizationService;
    private final EstablishmentService establishmentService;
    private final OrganizationUserService organizationUserService;
    private final InviteService inviteService;
    private final PlatformService platformService;
    private final CheckoutService checkoutService;
    private final OrganizationAddress address;
    private final PointService pointService;
    private final CentralLogin centralLogin;

    public AdminOrganizationController(
            OrganizationService organizationService,
            EstablishmentService establishmentService,
            OrganizationUserService organizationUserService,
            InviteService inviteService,
            PlatformService platformService,
            CheckoutService checkoutService,
            OrganizationAddress address,
            PointService pointService,
            CentralLogin centralLogin
    ) {
        this.organizationService = organizationService;
        this.establishmentService = establishmentService;
        this.organizationUserService = organizationUserService;
        this.inviteService = inviteService;
        this.platformService = platformService;
        this.checkoutService = checkoutService;
        this.address = address;
        this.pointService = pointService;
        this.centralLogin = centralLogin;
    }

    /** O que vem depois do nome no endereço de cada organização. Vazio enquanto elas não têm endereço próprio. */
    @ModelAttribute("domain")
    public String domain() {
        return address.domain();
    }

    @ModelAttribute("superAdmin")
    public boolean superAdmin() {
        return true;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("venues", platformService.venues());
        var standard = pointService.pricing();
        model.addAttribute("standardPrice", Money.format(standard.getMonthlyCents()));
        model.addAttribute("ownPrices", pointService.allOwnPricing().stream().collect(Collectors.toMap(
                OrganizationPricing::getOrganizationId, own -> Money.format(standard.with(own).getMonthlyCents()))));
        return "admin/organizations/list";
    }

    @GetMapping("/new")
    public String newForm() {
        return "admin/organizations/form";
    }

    @PostMapping
    public String create(
            @RequestParam String name,
            @RequestParam int screenLimit,
            @RequestParam String ownerName,
            @RequestParam String ownerEmail,
            Model model,
            RedirectAttributes flash
    ) {
        try {
            var registration = establishmentService.register(name, screenLimit, ownerName, ownerEmail);
            registration.inviteToken().ifPresentOrElse(
                    token -> flash.addFlashAttribute("inviteLink", inviteLink(token, ownerEmail)),
                    () -> flash.addFlashAttribute("success",
                            "Organização cadastrada. O administrador já tem conta e entra com ela."));
            return "redirect:/platform/organizations/" + registration.organization().getId();
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("name", name);
            model.addAttribute("screenLimit", screenLimit);
            model.addAttribute("ownerName", ownerName);
            model.addAttribute("ownerEmail", ownerEmail);
            return "admin/organizations/form";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable UUID id, Model model) {
        Organization organization = find(id);
        model.addAttribute("organization", organization);
        var standard = pointService.pricing();
        var own = pointService.ownPricing(id).orElseGet(() -> new OrganizationPricing(id));
        model.addAttribute("standard", standard);
        model.addAttribute("standardPrice", Money.format(standard.getMonthlyCents()));
        model.addAttribute("own", own);
        model.addAttribute("ownPrice", Money.toInput(own.getMonthlyCents()));
        var effective = standard.with(own);
        model.addAttribute("every", effective.getDiscountEvery());
        model.addAttribute("examples", PriceExample.of(effective));
        model.addAttribute("owners", organizationUserService.findByOrganizationIdFetchUser(id).stream()
                .filter(link -> link.isAdministrator())
                .map(link -> link.getUser())
                .toList());
        model.addAttribute("venue", platformService.venue(organization));
        model.addAttribute("demonstration", checkoutService.isDemonstration());
        model.addAttribute("payments", checkoutService.payments(id).stream().map(AccountController.Payment::of).toList());
        model.addAttribute("since", LocalDate.ofInstant(organization.getCreatedAt(), ScreenTerm.BRASILIA));
        model.addAttribute("belongings", establishmentService.belongingsOf(id));
        return "admin/organizations/detail";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable UUID id, @RequestParam String name, @RequestParam int screenLimit,
                         RedirectAttributes flash) {
        find(id);
        try {
            establishmentService.update(id, name, screenLimit);
            flash.addFlashAttribute("success", "Organização salva.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/platform/organizations/" + id;
    }

    @PostMapping("/{id}/services")
    public String services(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean roadTraffic,
                           @RequestParam(defaultValue = "false") boolean premiumAds,
                           @RequestParam(defaultValue = "false") boolean googleReviews, RedirectAttributes flash) {
        find(id);
        establishmentService.changeServices(id, roadTraffic, premiumAds, googleReviews);
        flash.addFlashAttribute("success", "Serviços à parte salvos.");
        return "redirect:/platform/organizations/" + id;
    }

    @PostMapping("/{id}/pricing")
    public String pricing(@PathVariable UUID id, @RequestParam String price,
                          @RequestParam(required = false) Integer discountEvery,
                          @RequestParam(required = false) Integer discountPercent,
                          @ModelAttribute PeriodDiscounts periods, RedirectAttributes flash) {
        find(id);
        try {
            pointService.changeOwnPricing(id, Money.parse(price), discountEvery, discountPercent, periods);
            flash.addFlashAttribute("success", "Preço salvo. A organização já vê o novo valor.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/platform/organizations/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, @RequestParam String typedName, RedirectAttributes flash) {
        String name = find(id).getName();
        try {
            establishmentService.delete(id, typedName);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/platform/organizations/" + id;
        }
        flash.addFlashAttribute("success", name + " foi excluído.");
        return "redirect:/platform/organizations";
    }

    @PostMapping("/{id}/owners/{userId}/invite")
    public String invite(@PathVariable UUID id, @PathVariable UUID userId, RedirectAttributes flash) {
        var link = organizationUserService.findByOrganizationIdFetchUser(id).stream()
                .filter(l -> l.getId().getUserId().equals(userId) && l.isAdministrator())
                .findFirst();
        if (link.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        try {
            flash.addFlashAttribute("inviteLink", inviteLink(inviteService.createFor(userId), link.get().getUser().getEmail()));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/platform/organizations/" + id;
    }

    private Organization find(UUID id) {
        try {
            return organizationService.findById(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    /** No login central o link só abre a tela com o e-mail escrito; quem prova o acesso é o e-mail confirmado. */
    private String inviteLink(String token, String email) {
        var link = ServletUriComponentsBuilder.fromCurrentContextPath();
        return centralLogin.enabled()
                ? link.path("/login/start").queryParam("new", 1).queryParam("email", "{e}").encode().buildAndExpand(email.strip()).toUriString()
                : link.path("/invite").queryParam("token", token).toUriString();
    }
}
