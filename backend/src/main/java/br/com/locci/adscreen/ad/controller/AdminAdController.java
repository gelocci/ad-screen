package br.com.locci.adscreen.ad.controller;

import java.util.Optional;
import java.util.Map;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.feeds.RoadService;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFigure;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.entity.AdMotion;
import br.com.locci.adscreen.ad.entity.AdNeon;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdPreviews;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.reviews.ReviewService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.entity.WallShape;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.WallService;
import br.com.locci.adscreen.weather.WeatherService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Controller
@RequestMapping({"/admin/ads", "/platform/ads"})
public class AdminAdController {

    private final AdService adService;
    private final AdminContextService context;
    private final OrganizationService organizationService;
    private final NewsService newsService;
    private final ScreenService screenService;
    private final WallService wallService;
    private final WeatherService weatherService;
    private final RoadService roadService;
    private final ReviewService reviewService;
    private final AdPreviews adPreviews;
    private final AdVideoResponse adVideo;

    public AdminAdController(
            AdService adService,
            AdminContextService context,
            OrganizationService organizationService,
            NewsService newsService,
            ScreenService screenService,
            WallService wallService,
            WeatherService weatherService,
            RoadService roadService,
            ReviewService reviewService,
            AdPreviews adPreviews,
            AdVideoResponse adVideo
    ) {
        this.adVideo = adVideo;
        this.adPreviews = adPreviews;
        this.screenService = screenService;
        this.wallService = wallService;
        this.weatherService = weatherService;
        this.roadService = roadService;
        this.reviewService = reviewService;
        this.newsService = newsService;
        this.adService = adService;
        this.context = context;
        this.organizationService = organizationService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) UUID organizationId, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            List<Ad> ads = organizationId == null ? adService.findAll() : adService.findByOrganization(organizationId);
            model.addAttribute("ads", ads.stream().collect(Collectors.groupingBy(ad -> ad.getOrganization().getId())));
            model.addAttribute("placements", adService.placementsByAd(ads));
            model.addAttribute("organizations", organizationService.findAll());
            model.addAttribute("organizationId", organizationId);
            return "admin/ads/platform";
        }
        List<Ad> ads = adService.findByOrganization(org.getId());
        Map<UUID, List<AdPlacement>> placements = adService.placementsByAd(ads);
        model.addAttribute("ads", ads);
        model.addAttribute("canEdit", context.canEdit(auth, org.getId()));
        model.addAttribute("placements", placements);
        model.addAttribute("roadProblems", ads.stream().collect(Collectors.toMap(Ad::getId, ad -> Stream.concat(roadProblems(ad, placements.get(ad.getId())).stream(), reviewProblems(ad, placements.get(ad.getId())).stream()).toList())));
        model.addAttribute("walls", wallService.findByOrganization(org.getId()));
        model.addAttribute("canAssemble", wallService.availableFor(org.getId()).size() >= WallShape.SMALLEST);
        model.addAttribute("venueManager", context.can(auth, org.getId(), Permission.SCREENS));
        return "admin/ads/list";
    }

    @GetMapping("/new")
    public String newForm(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        // o superadmin cria anúncios em nome de qualquer cliente
        model.addAttribute("canEdit", org == null || context.canEdit(auth, org.getId()));
        List<Organization> organizations = org == null ? organizationService.findAll() : List.of(org);
        model.addAttribute("organizations", organizations);
        model.addAttribute("ownScreens", adService.screensOf(organizations));
        model.addAttribute("roadTraffic", having(organizations, Organization::isRoadTraffic));
        model.addAttribute("premiumAds", having(organizations, Organization::isPremiumAds));
        model.addAttribute("googleReviews", having(organizations, Organization::isGoogleReviews));
        fillChoices(model, List.of());
        model.addAttribute("agendaWeek", adPreviews.week(org == null ? null : org.getId()));
        model.addAttribute("feeds", adPreviews.feeds(null, org == null ? null : org.getId()));
        fillWeather(model, org == null ? List.of() : screenService.findByOrganizationIdAndStatus(org.getId(), ScreenStatus.ACTIVE));
        return "admin/ads/form";
    }

    @PostMapping
    public String create(
            @RequestParam UUID organizationId,
            @ModelAttribute AdForm form,
            @RequestParam(defaultValue = "") List<UUID> screens,
            @RequestParam(defaultValue = "10") int seconds,
            Authentication auth,
            RedirectAttributes flash
    ) throws IOException {
        context.requireEditor(auth, organizationId);
        try {
            Ad ad = adService.create(organizationService.findById(organizationId), form.toDraft(), screens, seconds);
            flash.addFlashAttribute("success", screens.isEmpty() ? "Anúncio criado."
                    : "Anúncio criado. Ele aparece na TV em alguns segundos.");
            return "redirect:/admin/ads/" + ad.getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/ads/new";
        }
    }

    @GetMapping("/{id}")
    public String edit(@PathVariable UUID id, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Ad ad = adService.findAd(id);
        context.requireMember(auth, ad.getOrganization().getId());
        context.fillContext(auth, request, response, model);
        model.addAttribute("ad", ad);
        model.addAttribute("canEdit", context.canEdit(auth, ad.getOrganization().getId()));
        fillChoices(model, ad.getTopics());
        model.addAttribute("agendaWeek", adPreviews.week(ad.getOrganization().getId()));
        model.addAttribute("feeds", adPreviews.feeds(ad, ad.getOrganization().getId()));
        List<AdPlacement> placements = adService.placementsOf(id);
        model.addAttribute("placements", placements);
        // a cidade das TVs de outros locais quem escolhe é o local
        fillWeather(model, placements.stream().filter(p -> !p.isThirdParty()).map(AdPlacement::getScreen).toList());
        model.addAttribute("roadProblems", roadProblems(ad, placements));
        model.addAttribute("reviewProblems", reviewService.isOn() ? reviewProblems(ad, placements) : List.of());
        model.addAttribute("availableScreens", adService.screensAvailableFor(ad));
        model.addAttribute("roadTraffic", having(List.of(ad.getOrganization()), Organization::isRoadTraffic));
        model.addAttribute("premiumAds", having(List.of(ad.getOrganization()), Organization::isPremiumAds));
        model.addAttribute("googleReviews", having(List.of(ad.getOrganization()), Organization::isGoogleReviews));
        return "admin/ads/form";
    }

    @PostMapping("/{id}")
    public String update(
            @PathVariable UUID id,
            @ModelAttribute AdForm form,
            Authentication auth,
            RedirectAttributes flash
    ) throws IOException {
        requireAdEditor(auth, id);
        try {
            adService.update(id, form.toDraft());
            flash.addFlashAttribute("success", "Anúncio salvo.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ads/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        adService.delete(id);
        flash.addFlashAttribute("success", "Anúncio excluído.");
        return "redirect:/admin/ads";
    }

    @PostMapping("/{id}/placements")
    public String place(@PathVariable UUID id, @RequestParam UUID screenId, @RequestParam int seconds,
                        Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        try {
            AdPlacement placement = adService.place(id, screenId, seconds);
            flash.addFlashAttribute("success", placement.isThirdParty()
                    ? "Pedido enviado. O anúncio entra no ar quando o local aprovar."
                    : "Anúncio no ar nessa TV.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ads/" + id;
    }

    @PostMapping("/{id}/placements/{placementId}/delete")
    public String removePlacement(@PathVariable UUID id, @PathVariable UUID placementId,
                                  Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        if (!adService.findPlacement(placementId).getAd().getId().equals(id)) {
            throw new AccessDeniedException("Esta exibição é de outro anúncio.");
        }
        adService.removePlacement(placementId);
        flash.addFlashAttribute("success", "Anúncio retirado da TV.");
        return "redirect:/admin/ads/" + id;
    }

    /** Vê a foto quem é da organização do anúncio ou de um local onde ele foi pedido. */
    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID id, Authentication auth) {
        requireAdViewer(auth, id);
        return AdImageResponse.of(adService.findImage(id));
    }

    @GetMapping("/{id}/video")
    public void video(@PathVariable UUID id, Authentication auth, HttpServletResponse response,
                      @RequestHeader(name = "Range", required = false) String range) throws IOException {
        requireAdViewer(auth, id);
        adVideo.write(id, range, response);
    }

    @GetMapping("/{id}/items/{itemId}/image")
    public ResponseEntity<byte[]> itemImage(@PathVariable UUID id, @PathVariable UUID itemId, Authentication auth) {
        requireAdViewer(auth, id);
        return AdImageResponse.ofItem(adService.findItemImage(id, itemId));
    }

    @GetMapping("/{id}/photos/{photoId}")
    public ResponseEntity<byte[]> artPhoto(@PathVariable UUID id, @PathVariable UUID photoId, Authentication auth) {
        requireAdViewer(auth, id);
        return AdImageResponse.ofArt(adService.findArtPhoto(id, photoId));
    }

    private void requireAdViewer(Authentication auth, UUID id) {
        List<UUID> mine = context.getUserOrganizations(auth).stream().map(Organization::getId).toList();
        boolean allowed = context.isSuperAdmin(auth)
                || mine.contains(adService.findAd(id).getOrganization().getId())
                || adService.placementsOf(id).stream()
                    .map(p -> p.getScreen().getOrganization())
                    .anyMatch(o -> o != null && mine.contains(o.getId()));
        if (!allowed) {
            throw new AccessDeniedException("Sem permissão para ver esta foto.");
        }
    }

    private void requireAdEditor(Authentication auth, UUID adId) {
        context.requireEditor(auth, adService.findAd(adId).getOrganization().getId());
    }

    /** Por que o trânsito não passa. Sem os tempos, a TV esconde o anúncio, e ninguém saberia o motivo. */
    private List<String> roadProblems(Ad ad, List<AdPlacement> placements) {
        if (ad.getArt() == null || !ad.getArt().shows(AdArt.What.TRAFFIC) || placements.isEmpty()) {
            return List.of();
        }
        if (!ad.getOrganization().isRoadTraffic()) {
            return List.of("O trânsito não está liberado para esta empresa.");
        }
        if (!roadService.isOn()) {
            return List.of("O trânsito ainda não está ligado no AdScreen.");
        }
        return placements.stream().map(AdPlacement::getScreen).flatMap(screen -> (screen.getAddress() == null
                ? Optional.of("Falta o endereço da TV.")
                : roadService.problem(screen.getDeparture(), ad.getArt().places())).map(why -> screen.getPlaceName() + ": " + why).stream()).toList();
    }

    /** O mesmo, para as avaliações do Google. */
    private List<String> reviewProblems(Ad ad, List<AdPlacement> placements) {
        if (ad.getArt() == null || !ad.getArt().shows(AdArt.What.REVIEWS) || placements.isEmpty()) {
            return List.of();
        }
        if (!ad.getOrganization().isGoogleReviews()) {
            return List.of("As avaliações do Google não estão liberadas para esta empresa.");
        }
        if (!reviewService.isOn()) {
            return List.of("As avaliações do Google ainda não estão ligadas no AdScreen.");
        }
        return ad.getArt().reviewed().keySet().stream().flatMap(id -> reviewService.problem(id).stream()).distinct().toList();
    }

    /** Para a prévia de hora e tempo só mostrar a temperatura quando alguma dessas TVs for mostrar também. */
    private void fillWeather(Model model, List<Screen> screens) {
        List<Screen> own = screens.stream().filter(s -> !s.isFollower()).toList();
        model.addAttribute("weatherOn", weatherService.isOn());
        model.addAttribute("roadsOn", roadService.isOn());
        model.addAttribute("reviewsOn", reviewService.isOn());
        model.addAttribute("weatherCity", !weatherService.isOn() ? null
                : own.stream().map(Screen::getCity).filter(Objects::nonNull).findFirst().orElse(null));
        model.addAttribute("screensWithoutAddress", own.stream().filter(s -> s.getAddress() == null).toList());
        model.addAttribute("screensWithoutCity", own.stream().filter(s -> s.getCity() == null).toList());
    }

    /** As organizações que contrataram um serviço à parte. */
    private static String having(List<Organization> organizations, Predicate<Organization> service) {
        return organizations.stream().filter(service).map(o -> o.getId().toString()).collect(Collectors.joining(" "));
    }

    private void fillChoices(Model model, List<String> chosenTopics) {
        List<Edition.Topic> topics = newsService.latest().map(Edition::topics).orElse(List.of());
        model.addAttribute("topics", topics);
        // assunto escolhido que não saiu hoje continua na lista, para não se perder ao salvar
        model.addAttribute("missingTopics", chosenTopics.stream()
                .filter(id -> topics.stream().noneMatch(t -> t.id().equals(id))).toList());
        model.addAttribute("formats", AdFormat.values());
        model.addAttribute("neons", AdNeon.values());
        model.addAttribute("transitions", Transition.values());
        model.addAttribute("colors", AdColor.values());
        model.addAttribute("figures", AdFigure.values());
        model.addAttribute("effects", AdMotion.Effect.values());
        model.addAttribute("titleEntrances", AdMotion.TitleEntrance.values());
        model.addAttribute("badgeEntrances", AdMotion.BadgeEntrance.values());
    }
}
