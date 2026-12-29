package br.com.locci.adscreen.monitor;

import br.com.locci.adscreen.common.Mailer;
import br.com.locci.adscreen.common.Moments;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenSignal;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenRepository;
import br.com.locci.adscreen.screen.repository.ScreenSignalRepository;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/** O e-mail que a organização recebe quando uma TV dela sai do ar. É grátis, e ela liga e desliga no menu TVs. */
@Service
@Transactional
public class AlertService {

    private final OrganizationRepository organizations;
    private final OrganizationUserRepository members;
    private final ScreenRepository screens;
    private final ScreenSignalRepository signals;
    private final ScreenTermRepository terms;
    private final ScreenHistory history;
    private final OrganizationAddress address;
    private final Mailer mailer;
    private final JdbcTemplate jdbc;

    public AlertService(OrganizationRepository organizations, OrganizationUserRepository members, ScreenRepository screens,
                        ScreenSignalRepository signals, ScreenTermRepository terms, ScreenHistory history,
                        OrganizationAddress address, Mailer mailer, JdbcTemplate jdbc) {
        this.organizations = organizations;
        this.members = members;
        this.screens = screens;
        this.signals = signals;
        this.terms = terms;
        this.history = history;
        this.address = address;
        this.mailer = mailer;
        this.jdbc = jdbc;
    }

    /** O que aparece no menu TVs. minutes é nulo com o aviso desligado. */
    public record Settings(Integer minutes, List<Person> people) {
    }

    public record Person(UUID id, String name, boolean chosen) {
    }

    /** Vazio enquanto o AdScreen não envia e-mails: não haveria aviso nenhum. */
    @Transactional(readOnly = true)
    public Optional<Settings> settings(Organization organization) {
        return !mailer.enabled() ? Optional.empty() : Optional.of(new Settings(organization.getAlertMinutes(), peopleOf(organization.getId()).stream()
                .map(m -> new Person(m.getUser().getId(), m.getUser().getName(), m.isGettingAlerts())).toList()));
    }

    private List<OrganizationUser> peopleOf(UUID organizationId) {
        return members.findByOrganizationIdFetchUser(organizationId).stream()
                .sorted(Comparator.comparing(m -> m.getUser().getName(), String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** minutes nulo desliga e guarda quem recebia. Ao ligar sem escolher ninguém, recebe quem ligou. */
    public void change(UUID organizationId, String actor, Integer minutes, Collection<UUID> people) {
        Organization organization = organizations.findForUpdate(organizationId).orElseThrow();
        boolean turningOn = organization.getAlertMinutes() == null && minutes != null;
        List<OrganizationUser> all = peopleOf(organizationId);
        if (minutes != null && !turningOn) {
            if (all.stream().noneMatch(m -> people.contains(m.getUser().getId()))) {
                throw new IllegalArgumentException("Escolha quem recebe o aviso.");
            }
            all.forEach(m -> m.changeAlerts(people.contains(m.getUser().getId())));
        } else if (turningOn && all.stream().noneMatch(OrganizationUser::isGettingAlerts)) {
            all.stream().filter(m -> m.getUser().getEmail().equals(actor)).forEach(m -> m.changeAlerts(true));
        }
        organization.alertAfter(minutes);
    }

    @Transactional(readOnly = true)
    public List<UUID> watched() {
        return mailer.enabled() ? jdbc.queryForList("select id from organization where alert_minutes is not null", UUID.class) : List.of();
    }

    private record Off(Screen screen, String since) {
    }

    /** Um aviso por queda, com todas as TVs que passaram do tempo. */
    public void warn(UUID organizationId) {
        Organization organization = organizations.findById(organizationId).orElseThrow();
        if (organization.getAlertMinutes() == null) return;
        Duration patience = Duration.ofMinutes(organization.getAlertMinutes());
        Instant now = Instant.now();
        Set<UUID> expired = terms.findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream().filter(ScreenTerm::isExpired)
                .map(ScreenTerm::getScreenId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, Screen> watched = screens.findByOrganization_IdAndStatus(organizationId, ScreenStatus.ACTIVE).stream()
                .filter(s -> !s.isAwaitingDevice() && !expired.contains(s.getId())).collect(Collectors.toMap(Screen::getId, s -> s));
        List<ScreenSignal> last = signals.findAllById(watched.keySet());
        List<Off> off = new ArrayList<>();
        for (ScreenSignal signal : last) {
            Screen screen = watched.get(signal.getScreenId());
            Screen lead = screen.isFollower() ? watched.getOrDefault(screen.getWall().getLeadScreenId(), screen) : screen;
            ZoneId zone = history.zoneOf(lead);
            if (signal.getAlertedAt() != null || signal.isLive(now) || lead.isClosedAt(LocalTime.ofInstant(now, zone))
                    || history.silence(lead, signal, now).compareTo(patience) < 0) continue;
            off.add(new Off(screen, Moments.since(signal.getSeenAt().atZone(zone), LocalDate.ofInstant(now, zone))));
        }
        if (off.isEmpty()) return;
        off.sort(Comparator.comparing(o -> o.screen().getNumber()));
        long on = last.stream().filter(s -> s.isLive(now)).count();
        if (send(organization, off, on)) {
            off.forEach(o -> jdbc.update("update screen_signal set alerted_at = now() where screen_id = ?", o.screen().getId()));
        }
    }

    private boolean send(Organization organization, List<Off> off, long on) {
        String first = off.getFirst().screen().getName();
        String subject = off.size() > 1 ? off.size() + " TVs estão fora do ar"
                : (first.toLowerCase(Locale.ROOT).startsWith("tv") ? "A " : "A TV ") + first + " está fora do ar";
        String text = organization.getName() + "\n\n"
                + off.stream().map(o -> o.screen().getName() + ": sem sinal desde " + o.since()).collect(Collectors.joining("\n"))
                + (on == 0 ? "" : on == 1 ? "\n\n1 TV continua no ar." : "\n\n" + on + " TVs continuam no ar.")
                + (!address.enabled() ? "" : "\n\nVer: https://" + organization.getSlug() + "." + address.domain() + "/screens"
                    + (off.size() > 1 ? "" : "/" + off.getFirst().screen().getId())) + "\n";
        List<OrganizationUser> all = members.findByOrganizationIdFetchUser(organization.getId());
        List<OrganizationUser> chosen = all.stream().filter(OrganizationUser::isGettingAlerts).toList();
        // quem recebia saiu da organização: o aviso não pode ficar sem ninguém
        if (chosen.isEmpty()) chosen = all.stream().filter(OrganizationUser::isAdministrator).toList();
        boolean sent = false;
        for (OrganizationUser person : chosen) {
            sent |= mailer.send(person.getUser().getEmail(), subject, text);
        }
        return sent;
    }
}
