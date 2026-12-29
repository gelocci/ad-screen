package br.com.locci.adscreen.admin.service;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.repository.AdPlacementRepository;
import br.com.locci.adscreen.ad.repository.AdRepository;
import br.com.locci.adscreen.admin.service.DashboardService.Card;
import br.com.locci.adscreen.admin.service.DashboardService.Count;
import br.com.locci.adscreen.admin.service.DashboardService.Entry;
import br.com.locci.adscreen.admin.service.DashboardService.Place;
import br.com.locci.adscreen.admin.service.DashboardService.ScreenList;
import br.com.locci.adscreen.admin.service.DashboardService.State;
import br.com.locci.adscreen.common.Moments;
import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.monitor.ScreenHistory;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.repository.PointRequestRepository;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenSignal;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenSignalRepository;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** O que quem administra o AdScreen vê: todas as organizações, com as TVs e as pessoas de cada uma. */
@Service
@Transactional(readOnly = true)
public class PlatformService {

    private static final ZoneId BRASILIA = ScreenTerm.BRASILIA;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int SOON_DAYS = 7;

    private final OrganizationRepository organizations;
    private final ScreenRepository screens;
    private final ScreenSignalRepository signals;
    private final ScreenTermRepository terms;
    private final AppUserRepository users;
    private final OrganizationUserRepository links;
    private final AdRepository ads;
    private final AdPlacementRepository placements;
    private final PointRequestRepository requests;
    private final ContactMessageRepository messages;
    private final Cities cities;
    private final ScreenHistory history;

    public PlatformService(OrganizationRepository organizations, ScreenRepository screens, ScreenSignalRepository signals,
                           ScreenTermRepository terms, AppUserRepository users, OrganizationUserRepository links,
                           AdRepository ads, AdPlacementRepository placements, PointRequestRepository requests,
                           ContactMessageRepository messages, Cities cities, ScreenHistory history) {
        this.history = history;
        this.organizations = organizations;
        this.screens = screens;
        this.signals = signals;
        this.terms = terms;
        this.users = users;
        this.links = links;
        this.ads = ads;
        this.placements = placements;
        this.requests = requests;
        this.messages = messages;
        this.cities = cities;
    }

    // ── TVs ──

    /** Os filtros do menu TVs. */
    public enum Kind {
        LIVE("No ar"), OFF("Fora do ar"), CLOSED("Fora do horário"), INACTIVE("Inativas"), UNCLAIMED("Não ativadas");

        private final String label;

        Kind(String label) { this.label = label; }

        public String getLabel() { return label; }

        static Kind of(Card card) {
            if (card.inactive()) return INACTIVE;
            State state = card.entry().now().state();
            return state == State.ON ? LIVE : state == State.CLOSED ? CLOSED : OFF;
        }
    }

    /** Uma organização e as TVs dela, incluindo a vaga paga que ainda não tem cadastro. */
    public record Venue(Organization organization, List<Card> cards) {

        public Venue only(Kind kind) {
            return new Venue(organization, cards.stream().filter(c -> Kind.of(c) == kind).toList());
        }

        public long count(Kind kind) {
            return cards.stream().filter(c -> Kind.of(c) == kind).count();
        }

        /** "3 no ar, 1 fora do ar". */
        public String detail() {
            return detailOf(List.of(this));
        }

        /** A TV que vence antes. Nula quando nenhuma tem prazo. */
        public Card firstDue() {
            return cards.stream().filter(c -> c.term() != null)
                    .min(Comparator.comparing(c -> c.term().getPaidUntil())).orElse(null);
        }
    }

    private static String detailOf(List<Venue> venues) {
        String detail = Stream.of(Kind.LIVE, Kind.OFF, Kind.CLOSED, Kind.INACTIVE).map(kind -> {
            long n = venues.stream().mapToLong(v -> v.count(kind)).sum();
            return n == 0 ? null : n + " " + (kind == Kind.INACTIVE ? n == 1 ? "inativa" : "inativas"
                    : kind.getLabel().toLowerCase(Locale.ROOT));
        }).filter(Objects::nonNull).collect(Collectors.joining(", "));
        return detail.isEmpty() ? "nenhuma ainda" : detail;
    }

    public List<Venue> venues() {
        List<Organization> all = organizations.findAllByOrderByName();
        List<Screen> everyScreen = screens.findAll();
        Map<UUID, ScreenSignal> lastSignals = byId(signals.findAll(), ScreenSignal::getScreenId);
        Map<UUID, Ad> showing = onScreen(lastSignals.values());
        Map<UUID, List<Screen>> owned = everyScreen.stream().filter(s -> s.getOrganization() != null)
                .collect(Collectors.groupingBy(s -> s.getOrganization().getId()));
        Map<UUID, List<ScreenTerm>> paid = terms.findAll().stream()
                .sorted(Comparator.comparing(ScreenTerm::getPaidUntil).reversed())
                .collect(Collectors.groupingBy(ScreenTerm::getOrganizationId));
        return all.stream().map(o -> venue(o, owned.getOrDefault(o.getId(), List.of()),
                paid.getOrDefault(o.getId(), List.of()), lastSignals, showing)).toList();
    }

    public Venue venue(Organization organization) {
        List<Screen> owned = screens.findByOrganization_Id(organization.getId());
        Map<UUID, ScreenSignal> lastSignals = byId(signals.findAllById(owned.stream().map(Screen::getId).toList()), ScreenSignal::getScreenId);
        return venue(organization, owned, terms.findByOrganizationIdOrderByPaidUntilDesc(organization.getId()),
                lastSignals, onScreen(lastSignals.values()));
    }

    /** Os anúncios que as TVs ligadas dizem ter na tela. */
    private Map<UUID, Ad> onScreen(Collection<ScreenSignal> lastSignals) {
        Instant now = Instant.now();
        return byId(ads.findAllById(lastSignals.stream().filter(s -> s.isLive(now)).map(ScreenSignal::getAdId)
                .filter(Objects::nonNull).collect(Collectors.toSet())), Ad::getId);
    }

    /** O histórico de uma TV ativada. entry é a situação dela agora. */
    public ScreenHistory.History historyOf(Entry entry) {
        Screen screen = entry.screen();
        Screen lead = screen.isFollower() ? screens.findById(screen.getWall().getLeadScreenId()).orElse(screen) : screen;
        Map<UUID, Screen> mates = byId(screens.findByOrganization_IdAndStatus(screen.getOrganization().getId(), ScreenStatus.ACTIVE)
                .stream().filter(s -> !s.isAwaitingDevice() && !s.getId().equals(screen.getId())).toList(), Screen::getId);
        Instant now = Instant.now();
        long matesOn = signals.findAllById(mates.keySet()).stream().filter(s -> s.isLive(now)).count();
        Map<UUID, String> names = mates.values().stream().collect(Collectors.toMap(Screen::getId, Screen::getName));
        boolean watched = !Set.of(State.DRAFT, State.WAITING, State.EXPIRED).contains(entry.now().state());
        return history.of(screen, lead, signals.findById(screen.getId()).orElse(null), watched, names, matesOn);
    }

    /** As que abriram o QR code e ninguém ativou. */
    public List<Unclaimed> unclaimed() {
        return screens.findByOrganizationIsNullOrderByCreatedAtDesc().stream()
                .map(s -> new Unclaimed(s, LocalDateTime.ofInstant(s.getCreatedAt(), BRASILIA))).toList();
    }

    public record Unclaimed(Screen screen, LocalDateTime since) {
    }

    private Venue venue(Organization organization, List<Screen> owned, List<ScreenTerm> paid,
                        Map<UUID, ScreenSignal> lastSignals, Map<UUID, Ad> showing) {
        Map<UUID, Screen> byId = byId(owned, Screen::getId);
        Map<UUID, ScreenTerm> termOf = byId(paid.stream().filter(t -> t.getScreenId() != null).toList(), ScreenTerm::getScreenId);
        List<Entry> entries = owned.stream().map(s -> {
            Screen lead = s.isFollower() ? byId.getOrDefault(s.getWall().getLeadScreenId(), s) : s;
            ScreenSignal signal = lastSignals.get(s.getId());
            State state = state(s, lead, termOf.get(s.getId()), signal);
            Ad ad = state == State.ON && signal.getAdId() != null ? showing.get(signal.getAdId()) : null;
            String problem = state != State.OFF ? null : signal == null ? "Ainda sem sinal" : "Sem sinal desde " + since(signal, zoneOf(lead));
            return new Entry(s, new Place(s.getPlaceName(), null, s.getWall() != null, state, problem, ad, s.getCity(), null));
        }).toList();
        int active = (int) owned.stream().filter(s -> s.getStatus() == ScreenStatus.ACTIVE).count();
        return new Venue(organization,
                new ScreenList(entries, Math.max(0, organization.getScreenLimit() - active), paid).cards());
    }

    private State state(Screen screen, Screen lead, ScreenTerm term, ScreenSignal signal) {
        if (term != null && term.isExpired()) return State.EXPIRED;
        if (screen.isDraft()) return State.DRAFT;
        if (screen.isAwaitingDevice()) return State.WAITING;
        if (lead.isClosedAt(LocalTime.now(zoneOf(lead)))) return State.CLOSED;
        return signal != null && signal.isLive(Instant.now()) ? State.ON : State.OFF;
    }

    private ZoneId zoneOf(Screen lead) {
        return cities.find(lead.getCity()).map(City::zone).orElse(BRASILIA);
    }

    private static String since(ScreenSignal signal, ZoneId zone) {
        return Moments.since(signal.getSeenAt().atZone(zone), LocalDate.now(zone));
    }

    // ── Usuários ──

    /** organization é nula em quem administra o AdScreen e em quem não tem organização. */
    public record People(Organization organization, String title, List<Person> people) {
    }

    public record Person(AppUser user, String can, LocalDate since) {
    }

    /** Quem está em duas organizações aparece nas duas. */
    public List<People> people() {
        Map<UUID, AppUser> all = byId(users.findAll(), AppUser::getId);
        List<OrganizationUser> everyLink = links.findAllFetchOrganization();
        List<People> groups = new ArrayList<>();
        for (Organization o : organizations.findAllByOrderByName()) {
            List<Person> people = everyLink.stream().filter(l -> l.getId().getOrganizationId().equals(o.getId()))
                    .map(l -> person(all.get(l.getId().getUserId()), describe(l.access()))).sorted(BY_NAME).toList();
            if (!people.isEmpty()) groups.add(new People(o, o.getName(), people));
        }
        Set<UUID> linked = everyLink.stream().map(l -> l.getId().getUserId()).collect(Collectors.toSet());
        List<Person> loose = all.values().stream().filter(u -> !u.isSuperAdmin() && !linked.contains(u.getId()))
                .map(u -> person(u, null)).sorted(BY_NAME).toList();
        if (!loose.isEmpty()) groups.add(new People(null, "Sem organização", loose));
        groups.add(new People(null, "AdScreen", all.values().stream().filter(AppUser::isSuperAdmin)
                .map(u -> person(u, "Administra o AdScreen")).sorted(BY_NAME).toList()));
        return groups;
    }

    private static final Comparator<Person> BY_NAME = Comparator.comparing(p -> p.user().getName(), String.CASE_INSENSITIVE_ORDER);

    private static Person person(AppUser user, String can) {
        return new Person(user, can, LocalDate.ofInstant(user.getCreatedAt(), BRASILIA));
    }

    private static String describe(Access access) {
        if (access.administrator()) return "Administrador";
        String can = Arrays.stream(Permission.values()).filter(access::can).map(Permission::getLabel).collect(Collectors.joining(", "));
        return can.isEmpty() ? "Só olha" : can;
    }

    // ── Dashboard ──

    /** soldThisMonth é a soma das contratações do mês, já formatada. */
    public record Overview(List<Count> counts, List<Off> off, long waiting, String oldestMessage, List<Absent> absent, List<Due> due,
                           List<Sale> sales, String month, String soldThisMonth) {
    }

    /** As TVs de uma organização que estão fora do ar. */
    public record Off(String title, String detail, String action, UUID organizationId, UUID screenId) {

        static Off of(Venue venue) {
            List<Entry> entries = venue.only(Kind.OFF).cards().stream().map(Card::entry).toList();
            Organization o = venue.organization();
            if (entries.size() == 1) {
                Entry one = entries.getFirst();
                return new Off(one.screen().getName() + " está fora do ar", o.getName() + ". " + one.now().problem() + ".",
                        "Ver TV", o.getId(), one.screen().getId());
            }
            return new Off(entries.size() + " TVs estão fora do ar",
                    o.getName() + ". " + entries.stream().map(e -> e.screen().getName()).collect(Collectors.joining(", ")) + ".",
                    "Ver TVs", o.getId(), null);
        }
    }

    /** O administrador de uma organização que ainda não entrou. */
    public record Absent(Organization organization, AppUser user, LocalDate since) {
    }

    /** As TVs de uma organização que vencem no mesmo dia. */
    public record Due(Organization organization, String screens, LocalDate day, boolean expired) {
    }

    public record Sale(Organization organization, String what, LocalDate day, String amount, String paidWith) {

        static Sale of(PointRequest r) {
            int added = r.getQuantity() - r.getRenewed();
            String renewed = r.getRenewed() == 0 ? null : r.getRenewed() + (r.getRenewed() == 1 ? " TV renovada" : " TVs renovadas");
            String more = added == 0 ? null : added + (added == 1 ? " TV" : " TVs");
            return new Sale(r.getOrganization(),
                    Stream.of(more, renewed).filter(Objects::nonNull).collect(Collectors.joining(" e "))
                            + (r.getMonths() == null ? "" : " por " + PeriodDiscounts.label(r.getMonths())),
                    LocalDate.ofInstant(r.getCreatedAt(), BRASILIA), Money.format(r.getAddedCents()), r.getPaidWith());
        }
    }

    public Overview overview() {
        List<Venue> venues = venues();
        LocalDate today = ScreenTerm.today();
        LocalDate firstDay = today.withDayOfMonth(1);
        List<AppUser> everyone = users.findAll();
        Map<UUID, AppUser> byId = byId(everyone, AppUser::getId);
        long newcomers = venues.stream().filter(v -> !day(v.organization().getCreatedAt()).isBefore(firstDay)).count();
        long absentUsers = everyone.stream().filter(u -> !u.hasAccess()).count();
        long total = ads.count();
        long unused = total - placements.countAdsOnScreens();
        long waiting = messages.countByAnsweredFalse();

        List<Count> counts = List.of(
                new Count("organizations", "Organizações", venues.size(),
                        newcomers == 0 ? "nenhuma nova este mês" : newcomers == 1 ? "1 nova este mês" : newcomers + " novas este mês",
                        "/platform/organizations"),
                new Count("screens", "TVs", venues.stream().mapToLong(v -> v.cards().size()).sum(), detailOf(venues), "/platform/screens"),
                new Count("ads", "Anúncios", total,
                        total == 0 ? "nenhum criado" : unused == 0 ? "todos em alguma TV" : unused + " em nenhuma TV", "/platform/ads"),
                new Count("users", "Usuários", everyone.size(),
                        absentUsers == 0 ? "todos já entraram" : absentUsers == 1 ? "1 ainda não entrou" : absentUsers + " ainda não entraram",
                        "/platform/users"),
                new Count("messages", "Mensagens", waiting, "para responder", "/platform/messages"));

        List<Absent> absent = links.findAllFetchOrganization().stream().filter(OrganizationUser::isAdministrator)
                .map(l -> new Absent(l.getOrganization(), byId.get(l.getId().getUserId()), day(l.getOrganization().getCreatedAt())))
                .filter(a -> !a.user().hasAccess() && !a.user().isSuperAdmin()).toList();
        return new Overview(counts, venues.stream().filter(v -> v.count(Kind.OFF) > 0).map(Off::of).toList(), waiting,
                messages.findFirstByAnsweredFalseOrderByCreatedAt().map(ContactMessage::getCreatedAt)
                        .map(when -> day(when).format(DAY)).orElse(null),
                absent, due(venues, today.plusDays(SOON_DAYS)),
                requests.findTop20ByStatusOrderByCreatedAtDesc(PointRequest.Status.APPROVED).stream().map(Sale::of).toList(),
                today.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.of("pt", "BR")),
                Money.format(requests.soldSince(firstDay.atStartOfDay(BRASILIA).toInstant())));
    }

    /** As vencidas e as que vencem logo. A que renova sozinha não precisa de ninguém. */
    private static List<Due> due(List<Venue> venues, LocalDate until) {
        List<Due> due = new ArrayList<>();
        for (Venue venue : venues) {
            venue.cards().stream().filter(c -> c.expired() || c.renewable() && !c.term().getPaidUntil().isAfter(until))
                    .collect(Collectors.groupingBy(c -> c.term().getPaidUntil(), TreeMap::new, Collectors.toList()))
                    .forEach((day, cards) -> due.add(new Due(venue.organization(),
                            cards.stream().map(Card::name).collect(Collectors.joining(", ")), day, cards.getFirst().expired())));
        }
        due.sort(Comparator.comparing(Due::day));
        return due;
    }

    private static LocalDate day(Instant moment) {
        return LocalDate.ofInstant(moment, BRASILIA);
    }

    private static <T> Map<UUID, T> byId(List<T> all, Function<T, UUID> id) {
        return all.stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a));
    }
}
