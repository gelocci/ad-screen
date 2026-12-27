package br.com.locci.adscreen.agenda;

import br.com.locci.adscreen.agenda.Agenda.Person;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Os aniversários de cada empresa. Quem pode mexer é conferido no controller. */
@Service
@Transactional
public class AgendaService {

    private static final Locale BRAZIL = Locale.of("pt", "BR");
    private static final List<String> WEEKDAYS =
            List.of("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo");
    private static final int MAX_PEOPLE = 3000;
    /** Nome, dia/mês e, se quiser, a área. O ano é aceito porque costuma vir da planilha, e é descartado. */
    private static final Pattern LINE = Pattern.compile(
            "^(.+?)[\\s;,–-]+(\\d{1,2})/(\\d{1,2})(?:/\\d{2,4})?(?:[\\s;,–-]+(.*))?$");

    private final BirthdayRepository birthdays;

    public AgendaService(BirthdayRepository birthdays) {
        this.birthdays = birthdays;
    }

    @Transactional(readOnly = true)
    public List<Birthday> birthdaysOf(UUID organizationId) {
        return birthdays.findByOrganizationIdOrderByMonthAscDayAscNameAsc(organizationId);
    }

    /**
     * Uma pessoa por linha, como "Ana Souza 27/12 Vendas". Se uma linha estiver errada, nenhuma é guardada.
     * Quem já estava na lista não se repete. Devolve quantas entraram.
     */
    public int addBirthdays(UUID organizationId, String text) {
        List<Birthday> known = new ArrayList<>(birthdaysOf(organizationId));
        List<Birthday> added = new ArrayList<>();
        for (String line : text.lines().map(String::strip).filter(l -> !l.isEmpty()).toList()) {
            Birthday typed = parse(organizationId, line);
            if (known.stream().noneMatch(typed::isSame)) {
                known.add(typed);
                added.add(typed);
            }
        }
        if (known.size() > MAX_PEOPLE) {
            throw new IllegalArgumentException("A lista leva até " + MAX_PEOPLE + " pessoas.");
        }
        birthdays.saveAll(added);
        return added.size();
    }

    private static Birthday parse(UUID organizationId, String line) {
        String shown = line.length() > 60 ? line.substring(0, 60) + "…" : line;
        Matcher m = LINE.matcher(line);
        if (!m.matches()) {
            throw new IllegalArgumentException("Não entendi \"" + shown + "\". Escreva como: Ana Souza 27/12");
        }
        try {
            MonthDay date = MonthDay.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)));
            return Birthday.create(organizationId, required(m.group(1), 40, "O nome"), date,
                    optional(m.group(4), 30, "A área"));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Esse dia não existe: \"" + shown + "\".");
        }
    }

    public void deleteBirthday(UUID id) { birthdays.deleteById(id); }

    @Transactional(readOnly = true)
    public Birthday findBirthday(UUID id) {
        return birthdays.findById(id).orElseThrow(() -> new NoSuchElementException("Pessoa não encontrada."));
    }

    /** Quem faz aniversário nesta semana, de segunda a domingo. */
    @Transactional(readOnly = true)
    public Agenda week(UUID organizationId, LocalDate today) {
        List<Birthday> everyone = birthdaysOf(organizationId);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Person> people = monday.datesUntil(monday.plusDays(7))
                .flatMap(date -> everyone.stream().filter(b -> b.isOn(date)).map(b -> person(b, date, today)))
                .toList();
        return new Agenda(until(today), people);
    }

    private static Person person(Birthday b, LocalDate date, LocalDate today) {
        String[] words = b.getName().split("\\s+");
        String first = words[0];
        String last = words[words.length - 1];
        return new Person(date.equals(today) ? "Hoje" : WEEKDAYS.get(date.getDayOfWeek().getValue() - 1),
                date.getDayOfMonth(), date.equals(today),
                b.getName().length() > 18 && words.length > 2 ? first + " " + last : b.getName(), first,
                (initial(first) + (words.length > 1 ? initial(last) : "")).toUpperCase(BRAZIL), b.getNote());
    }

    private static String initial(String word) {
        return word.substring(0, word.offsetByCodePoints(0, 1));
    }

    /** Uma folga depois da meia-noite, para a TV receber o dia novo antes de o anterior sair. */
    private static long until(LocalDate today) {
        return today.plusDays(1).atTime(0, 5).toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static String required(String text, int max, String field) {
        String value = optional(text, max, field);
        if (value == null) {
            throw new IllegalArgumentException(field + " não pode ficar em branco.");
        }
        return value;
    }

    private static String optional(String text, int max, String field) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip().replaceAll("\\s+", " ");
        if (value.length() > max) {
            throw new IllegalArgumentException(field + " pode ter no máximo " + max + " caracteres: \"" + value + "\".");
        }
        return value;
    }
}
