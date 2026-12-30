package br.com.locci.adscreen.feeds;

import biweekly.Biweekly;
import biweekly.ICalendar;
import biweekly.component.VEvent;
import biweekly.io.TimezoneInfo;
import biweekly.property.DateOrDateTimeProperty;
import biweekly.util.com.google.ical.compat.javautil.DateIterator;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Uma agenda em iCal, do Google ou do Outlook. Os compromissos de hoje e de amanhã viram 0.inicio, 0.fim, 0.nome, 0.lugar e 0.dias,
 * com a data em dias. O de ontem que passa da meia-noite também vem. O que está marcado como particular fica de fora.
 */
record CalendarFile(String text) {

    private static final Pattern LINK = Pattern.compile("https?://(calendar\\.google\\.com|outlook\\.[\\w.]+)/.*|https?://[^?#]+\\.ics([?#].*)?");
    private static final Pattern EMBED = Pattern.compile("https://calendar\\.google\\.com/calendar/(?:u/\\d+/)?embed\\?(?:.*&)?src=([^&#]+).*");
    private static final Pattern ZONE = Pattern.compile("(?m)^X-WR-TIMEZONE:\\s*(\\S+)");
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MAX_REPEATS = 500; // de um só compromisso, na janela de dias

    /** Um dia de um compromisso. Sem from, é o dia todo. */
    private record Entry(LocalDate day, String from, String to, String name, String place) {
    }

    static boolean isCalendar(String address) {
        return LINK.matcher(address).matches();
    }

    /** O link de uma agenda pública abre uma página. Este baixa a mesma agenda. */
    static String download(String address) {
        Matcher embed = EMBED.matcher(address);
        return embed.matches() ? "https://calendar.google.com/calendar/ical/" + embed.group(1) + "/public/basic.ics" : address;
    }

    Map<String, String> fields(int most, UnaryOperator<String> clean, Instant now) throws IOException {
        List<Entry> entries;
        try {
            entries = entries(clean, now);
        } catch (RuntimeException e) {
            throw new IOException("agenda que não dá para ler", e);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("total", String.valueOf(entries.size())); // um dia livre também é uma resposta
        for (int i = 0; i < entries.size() && fields.size() + 5 <= most; i++) {
            Entry e = entries.get(i);
            put(fields, i + ".inicio", e.from());
            put(fields, i + ".fim", e.to());
            put(fields, i + ".nome", e.name());
            put(fields, i + ".lugar", e.place());
            put(fields, i + ".dias", e.day().toString());
        }
        return fields;
    }

    private static void put(Map<String, String> fields, String name, String value) {
        if (value != null && !value.isEmpty()) {
            fields.put(name, value);
        }
    }

    private List<Entry> entries(UnaryOperator<String> clean, Instant now) throws IOException {
        ICalendar calendar = Biweekly.parse(text).defaultTimezone(TimeZone.getTimeZone(zone())).first();
        if (calendar == null) {
            throw new IOException("sem agenda");
        }
        ZoneId zone = zone();
        LocalDate today = LocalDate.ofInstant(now, zone);
        Instant from = today.minusDays(1).atStartOfDay(zone).toInstant();
        Instant until = today.plusDays(2).atStartOfDay(zone).toInstant();

        // a repetição que mudou de hora, ou foi cancelada, vem à parte e tira a original do lugar
        Set<String> moved = new HashSet<>();
        for (VEvent event : calendar.getEvents()) {
            if (event.getRecurrenceId() != null && event.getRecurrenceId().getValue() != null) {
                moved.add(uid(event) + event.getRecurrenceId().getValue().getTime());
            }
        }
        List<Entry> entries = new ArrayList<>();
        for (VEvent event : calendar.getEvents()) {
            DateOrDateTimeProperty start = event.getDateStart();
            String name = event.getSummary() == null || event.getSummary().getValue() == null ? "" : clean.apply(event.getSummary().getValue());
            if (start == null || start.getValue() == null || name.isEmpty() || isHidden(event)) {
                continue;
            }
            String place = event.getLocation() == null || event.getLocation().getValue() == null ? "" : clean.apply(event.getLocation().getValue());
            boolean allDay = !start.getValue().hasTime();
            Duration length = length(event, allDay);
            if (event.getRecurrenceId() != null || event.getRecurrenceRule() == null && event.getRecurrenceDates().isEmpty()) {
                add(entries, start.getValue().toInstant(), length, allDay, name, place, zone, today);
                continue;
            }
            TimezoneInfo zones = calendar.getTimezoneInfo();
            TimeZone own = zones.isFloating(start) || zones.getTimezone(start) == null ? TimeZone.getTimeZone(zone) : zones.getTimezone(start).getTimeZone();
            DateIterator dates = event.getDateIterator(own);
            dates.advanceTo(Date.from(from.minus(length)));
            for (int i = 0; i < MAX_REPEATS && dates.hasNext(); i++) {
                Instant at = dates.next().toInstant();
                if (!at.isBefore(until)) {
                    break;
                }
                if (!moved.contains(uid(event) + at.toEpochMilli())) {
                    add(entries, at, length, allDay, name, place, zone, today);
                }
            }
        }
        entries.sort(Comparator.comparing(Entry::day).thenComparing(e -> e.from() == null ? "" : e.from()).thenComparing(Entry::name));
        return entries;
    }

    /** Um compromisso de vários dias aparece em cada um deles. */
    private static void add(List<Entry> entries, Instant start, Duration length, boolean allDay, String name, String place, ZoneId zone, LocalDate today) {
        ZonedDateTime from = start.atZone(zone);
        ZonedDateTime to = start.plus(length).atZone(zone);
        LocalDate first = from.toLocalDate();
        boolean single = !allDay && length.compareTo(Duration.ofDays(1)) < 0;
        LocalDate last = single || length.isZero() ? first : to.minusSeconds(1).toLocalDate();
        for (LocalDate day = first.isBefore(today.minusDays(1)) ? today.minusDays(1) : first; !day.isAfter(last) && !day.isAfter(today.plusDays(1)); day = day.plusDays(1)) {
            boolean starts = !allDay && day.equals(first);
            boolean ends = !allDay && day.equals(last) && !single;
            if (day.isBefore(today) && !(single && to.toLocalDate().isAfter(first))) {
                continue; // de ontem, só o que passa da meia-noite
            }
            entries.add(new Entry(day, starts ? TIME.format(from) : ends ? "00:00" : null,
                    starts ? single ? length.isZero() ? null : TIME.format(to) : "23:59" : ends ? TIME.format(to) : null, name, place));
        }
    }

    private static Duration length(VEvent event, boolean allDay) {
        if (event.getDateEnd() != null && event.getDateEnd().getValue() != null) {
            Duration length = Duration.between(event.getDateStart().getValue().toInstant(), event.getDateEnd().getValue().toInstant());
            return length.isNegative() ? Duration.ZERO : length;
        }
        if (event.getDuration() != null && event.getDuration().getValue() != null) {
            return Duration.ofMillis(Math.max(0, event.getDuration().getValue().toMillis()));
        }
        return allDay ? Duration.ofDays(1) : Duration.ZERO;
    }

    private static boolean isHidden(VEvent event) {
        return event.getStatus() != null && event.getStatus().isCancelled()
                || event.getClassification() != null && !event.getClassification().isPublic();
    }

    private static String uid(VEvent event) {
        return event.getUid() == null ? "" : event.getUid().getValue() + " ";
    }

    private ZoneId zone() {
        Matcher own = ZONE.matcher(text);
        try {
            return own.find() && !own.group(1).matches("(Etc/)?(UTC|GMT)") ? ZoneId.of(own.group(1)) : BRASILIA; // as públicas do Google dizem UTC
        } catch (DateTimeException e) {
            return BRASILIA; // o Outlook escreve nomes do Windows
        }
    }
}
