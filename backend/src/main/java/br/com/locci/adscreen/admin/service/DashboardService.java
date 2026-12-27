package br.com.locci.adscreen.admin.service;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.ScreenSignal;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenSignalRepository;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** O que o estabelecimento vê ao entrar: as quantidades, o que precisa dele, o que está passando e o que acaba logo. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final int SOON_DAYS = 7;

    private final ScreenRepository screenRepository;
    private final ScreenSignalRepository signalRepository;
    private final OrganizationUserRepository userRepository;
    private final AdService adService;
    private final Cities cities;
    private final PointService pointService;

    public DashboardService(ScreenRepository screenRepository, ScreenSignalRepository signalRepository,
                            OrganizationUserRepository userRepository, AdService adService, Cities cities,
                            PointService pointService) {
        this.screenRepository = screenRepository;
        this.signalRepository = signalRepository;
        this.userRepository = userRepository;
        this.adService = adService;
        this.cities = cities;
        this.pointService = pointService;
    }

    public record Dashboard(List<Count> counts, List<Place> places, List<Ending> ending, int ads, List<Screen> drafts) {
    }

    public record Count(String kind, String label, long value, String detail, String link) {
    }

    /** Uma TV sozinha ou um painel inteiro. ad é nulo quando não há nada na tela. */
    public record Place(String name, String link, boolean wall, State state, String problem, Ad ad, String city,
                        String next) {
    }

    public enum State {
        ON("No ar", "badge-active"),
        PARTLY("Falta TV", "badge-pending"),
        EMPTY("Sem anúncio", "badge-pending"),
        ASSEMBLING("Falta montar", "badge-pending"),
        CLOSED("Fora do horário", "badge-inactive"),
        DRAFT("Não ativada", "badge-inactive"),
        WAITING("Falta ligar", "badge-pending"),
        OFF("Fora do ar", "badge-expired");

        private final String label;
        private final String cssClass;

        State(String label, String cssClass) {
            this.label = label;
            this.cssClass = cssClass;
        }

        public String getLabel() { return label; }
        public String getCssClass() { return cssClass; }
    }

    public record Ending(Ad ad, String when) {
    }

    public Dashboard of(Organization organization) {
        List<Screen> screens = screenRepository.findByOrganization_IdAndStatus(organization.getId(), ScreenStatus.ACTIVE);
        Map<UUID, ScreenSignal> signals = signalRepository.findAllById(screens.stream().map(Screen::getId).toList())
                .stream().collect(Collectors.toMap(ScreenSignal::getScreenId, s -> s));
        List<Ad> ads = adService.findByOrganization(organization.getId());
        List<Ending> ending = ending(ads);

        List<Place> places = new ArrayList<>();
        int working = 0;
        int resting = 0;
        int waiting = 0;
        for (List<Screen> together : byPlace(screens)) {
            Place place = place(together.getFirst(), together, signals);
            places.add(place);
            if (place.state() == State.WAITING) waiting++;
            if (place.state() == State.CLOSED) resting += together.size();
            if (place.state() == State.ON || place.state() == State.PARTLY) {
                working += (int) together.stream().filter(s -> isLive(signals.get(s.getId()))).count();
            }
        }
        List<Screen> drafts = drafts(organization);
        int total = screens.size() + drafts.size();
        long users = userRepository.countByIdOrganizationId(organization.getId());
        return new Dashboard(List.of(
                new Count("screens", "TVs", total, screensDetail(total, working, resting, waiting, drafts.size()), "/admin/screens"),
                new Count("ads", "Anúncios", ads.size(), adsDetail(ads.size(), ending.size()), "/admin/ads"),
                new Count("users", "Usuários", users, users == 1 ? "só você" : "com acesso ao painel", "/admin/users")
        ), places, ending, ads.size(), drafts);
    }

    private List<Screen> drafts(Organization organization) {
        return screenRepository.findByOrganization_IdAndStatus(organization.getId(), ScreenStatus.INACTIVE).stream()
                .sorted(Comparator.comparing(Screen::getNumber)).toList();
    }

    private static String screensDetail(int total, int working, int resting, int waiting, int drafts) {
        if (total == 0) return "nenhuma cadastrada";
        if (working == total) return total == 1 ? "no ar" : "todas no ar";
        if (resting == total) return "fora do horário";
        if (drafts == total) return total == 1 ? "falta ativar" : "faltam ativar";
        int troubled = total - working - resting - waiting - drafts;
        return working + " no ar" + (resting == 0 ? "" : ", " + resting + " fora do horário")
                + (troubled == 0 ? "" : ", " + troubled + " com problema")
                + (waiting == 0 ? "" : ", " + waiting + " para ligar")
                + (drafts == 0 ? "" : ", " + drafts + " para ativar");
    }

    /** O menu TVs: uma por uma, mesmo as de um painel. contracted conta as já pagas, com ou sem TV cadastrada. */
    public record ScreenList(List<Entry> entries, int contracted, int vacant) {

        private static final int SHOWN_VACANCIES = 3;

        /** Na ordem dos números. As já pagas que faltam cadastrar ficam nos números que vão receber. */
        public List<Card> cards() {
            SortedMap<Integer, Card> cards = new TreeMap<>();
            entries.forEach(e -> cards.put(e.screen().getNumber(), new Card(e.screen().getNumber(), e)));
            int missing = vacant - hiddenVacancies();
            for (int number = 1; missing > 0; number++) {
                if (cards.putIfAbsent(number, new Card(number, null)) == null) missing--;
            }
            return List.copyOf(cards.values());
        }

        public int hiddenVacancies() {
            return Math.max(0, vacant - SHOWN_VACANCIES);
        }

        public int total() {
            return entries.size() + vacant;
        }

        public long active() {
            return entries.stream().filter(e -> !e.screen().isDraft()).count();
        }

        public long count(String group) {
            return group.equals("vacant") ? vacant : entries.stream().filter(e -> e.group().equals(group)).count();
        }
    }

    /** entry é nulo quando a TV está paga e falta cadastrar. */
    public record Card(int number, Entry entry) {
    }

    /** paid e priced só dizem algo de uma TV que falta ativar: se já há uma vaga paga para ela, e se há preço. */
    public record Entry(Screen screen, Place now, boolean paid, boolean priced) {

        private boolean owes() {
            return now.state() == State.DRAFT && priced && !paid;
        }

        public String label() {
            return now.state() != State.DRAFT ? now.state().getLabel() : paid ? "Já paga" : owes() ? "Falta pagar" : "Não ativada";
        }

        public String cssClass() {
            return now.state() != State.DRAFT ? now.state().getCssClass()
                    : paid ? "badge-active" : owes() ? "badge-pending" : "badge-inactive";
        }

        public String problem() {
            return now.state() != State.DRAFT ? now.problem()
                    : "Inativa: " + (paid ? "já paga, falta ativar" : owes() ? "cadastrada, falta pagar" : "cadastrada, falta ativar");
        }

        /** O filtro da lista em que ela aparece. */
        public String group() {
            return switch (now.state()) {
                case DRAFT -> owes() ? "unpaid" : "draft";
                case WAITING -> "waiting";
                case CLOSED -> "closed";
                default -> now.problem() == null ? "live" : "trouble";
            };
        }
    }

    public ScreenList screensOf(Organization organization) {
        List<Screen> active = screenRepository.findByOrganization_IdAndStatus(organization.getId(), ScreenStatus.ACTIVE);
        List<Screen> drafts = drafts(organization);
        int free = Math.max(0, organization.getScreenLimit() - active.size());
        boolean priced = pointService.pricingFor(organization.getId()).getMonthlyCents() != null;
        // as vagas livres são primeiro das que já estão cadastradas
        Set<Screen> paid = drafts.stream().limit(free).collect(Collectors.toSet());
        List<Entry> entries = Stream.concat(active.stream(), drafts.stream()).sorted(Comparator.comparing(Screen::getNumber))
                .map(s -> entry(s, paid.contains(s), priced)).toList();
        return new ScreenList(entries, Math.max(organization.getScreenLimit(), active.size()), free - paid.size());
    }

    public Entry entry(Screen screen) {
        return screen.isDraft() ? screensOf(screen.getOrganization()).entries().stream()
                .filter(e -> e.screen().getId().equals(screen.getId())).findFirst().orElseThrow() : entry(screen, false, false);
    }

    private Entry entry(Screen screen, boolean paid, boolean priced) {
        Screen lead = screen.isFollower()
                ? screenRepository.findById(screen.getWall().getLeadScreenId()).orElse(screen) : screen;
        Map<UUID, ScreenSignal> signals = signalRepository.findById(screen.getId())
                .map(s -> Map.of(s.getScreenId(), s)).orElse(Map.of());
        return new Entry(screen, place(lead, List.of(screen), signals), paid, priced);
    }

    private static String adsDetail(int total, int ending) {
        if (total == 0) return "nenhum criado";
        return ending == 0 ? "nenhum acaba em breve" : ending == 1 ? "1 acaba em breve" : ending + " acabam em breve";
    }

    /** As TVs de um painel ficam juntas, com a que manda na programação em primeiro. */
    private static List<List<Screen>> byPlace(List<Screen> screens) {
        Map<UUID, List<Screen>> places = new HashMap<>();
        screens.forEach(s -> places.computeIfAbsent(s.getWall() == null ? s.getId() : s.getWall().getId(),
                id -> new ArrayList<>()).add(s));
        places.values().forEach(list -> list.sort(Comparator.comparing(Screen::isFollower)));
        return places.values().stream()
                .sorted(Comparator.comparing(list -> list.getFirst().getPlaceName(), String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** lead é a TV que manda na programação, na cidade e no horário das outras. */
    private Place place(Screen lead, List<Screen> screens, Map<UUID, ScreenSignal> signals) {
        boolean wall = lead.getWall() != null;
        ZonedDateTime now = ZonedDateTime.now(cities.find(lead.getCity()).map(City::zone).orElse(BRASILIA));
        List<Ad> playlist = adService.playlist(lead.getId()).stream().map(AdPlacement::getAd)
                .filter(ad -> !ad.hasEnded(now.toLocalDateTime())).toList();
        List<ScreenSignal> live = screens.stream().map(s -> signals.get(s.getId())).filter(DashboardService::isLive).toList();
        int silent = screens.size() - live.size();

        State state = State.ON;
        String problem = null;
        boolean assembling = wall && !lead.getWall().isReady();
        if (lead.isDraft()) {
            state = State.DRAFT;
            problem = "Cadastrada, ainda não ativada";
        } else if (lead.isAwaitingDevice()) {
            state = State.WAITING;
            problem = "Falta ligar o aparelho";
        } else if (!assembling && lead.isClosedAt(now.toLocalTime())) {
            state = State.CLOSED; // muita loja desliga a TV da tomada ao fechar: sem sinal, aqui, não é problema
        } else if (live.isEmpty()) {
            state = State.OFF;
            problem = screens.stream().map(s -> signals.get(s.getId())).filter(Objects::nonNull)
                    .map(ScreenSignal::getSeenAt).max(Comparator.naturalOrder())
                    .map(seen -> "Sem sinal desde " + since(seen.atZone(now.getZone()), now.toLocalDate()))
                    .orElse("Ainda sem sinal");
        } else if (assembling) {
            state = State.ASSEMBLING;
            problem = "Falta dizer onde está cada TV";
        } else if (playlist.isEmpty()) {
            state = State.EMPTY;
            problem = "Nada na programação";
        } else if (silent > 0) {
            state = State.PARTLY;
            problem = silent == 1 ? "1 das " + screens.size() + " TVs está sem sinal"
                    : silent + " das " + screens.size() + " TVs estão sem sinal";
        }

        int shown = state != State.ON && state != State.PARTLY ? -1 : live.stream()
                .sorted(Comparator.comparing(ScreenSignal::getSeenAt).reversed())
                .mapToInt(signal -> position(playlist, signal.getAdId())).filter(i -> i >= 0).findFirst().orElse(-1);
        String link = wall ? "/admin/walls/" + lead.getWall().getId() : "/admin/screens/" + lead.getId() + "/ads";
        String next = state == State.CLOSED ? (lead.getOpensAt().getHour() < 2 ? "Volta à " : "Volta às ") + hour(lead.getOpensAt()) : shown < 0 || playlist.size() < 2 ? null
                : (!wall && lead.getLayout() == ScreenLayout.DOUBLE ? "Ao lado: " : "A seguir: ")
                    + playlist.get((shown + 1) % playlist.size()).getTitle();
        return new Place(lead.getPlaceName(), link, wall, state, problem, shown < 0 ? null : playlist.get(shown),
                lead.getCity(), next);
    }

    private static boolean isLive(ScreenSignal signal) {
        return signal != null && signal.isLive(Instant.now());
    }

    private static int position(List<Ad> playlist, UUID adId) {
        for (int i = 0; i < playlist.size(); i++) {
            if (playlist.get(i).getId().equals(adId)) return i;
        }
        return -1;
    }

    /** Só a oferta relâmpago tem prazo. No horário de Brasília: um anúncio pode estar em TVs de várias cidades. */
    private static List<Ending> ending(List<Ad> ads) {
        LocalDateTime now = LocalDateTime.now(BRASILIA);
        return ads.stream()
                .filter(ad -> ad.getEndsAt() != null && !ad.hasEnded(now) && ad.getEndsAt().isBefore(now.plusDays(SOON_DAYS)))
                .sorted(Comparator.comparing(Ad::getEndsAt))
                .map(ad -> new Ending(ad, "Acaba " + until(ad.getEndsAt(), now.toLocalDate()))).toList();
    }

    private static String since(ZonedDateTime moment, LocalDate today) {
        LocalDate day = moment.toLocalDate();
        return day.equals(today) ? hour(moment.toLocalTime()) : (day.equals(today.minusDays(1)) ? "ontem" : date(day))
                + at(moment.toLocalTime());
    }

    private static String until(LocalDateTime moment, LocalDate today) {
        LocalDate day = moment.toLocalDate();
        return (day.equals(today) ? "hoje" : day.equals(today.plusDays(1)) ? "amanhã" : "em " + date(day))
                + at(moment.toLocalTime());
    }

    private static String date(LocalDate day) {
        return day.format(DateTimeFormatter.ofPattern("dd/MM"));
    }

    private static String at(LocalTime time) {
        return (time.getHour() < 2 ? ", à " : ", às ") + hour(time);
    }

    private static String hour(LocalTime time) {
        return time.getHour() + "h" + (time.getMinute() == 0 ? "" : "%02d".formatted(time.getMinute()));
    }
}
