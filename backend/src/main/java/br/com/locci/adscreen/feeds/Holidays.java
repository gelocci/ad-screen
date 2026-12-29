package br.com.locci.adscreen.feeds;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Os feriados nacionais e as datas do comércio. São sempre os mesmos ou contam da Páscoa, então não dependem de ninguém de fora. */
public final class Holidays {

    private static final int COMING = 12;

    /** date como "2027-01-01". national: feriado ou ponto facultativo nacional. As outras são datas do comércio. */
    public record Holiday(String date, String name, boolean national) {
    }

    private Holidays() {
    }

    /** Os próximos, com o de hoje. */
    public static List<Holiday> from(LocalDate today) {
        return Stream.concat(of(today.getYear()), of(today.getYear() + 1)).filter(d -> !d.date.isBefore(today))
                .sorted(Comparator.comparing(Day::date)).limit(COMING)
                .map(d -> new Holiday(d.date.toString(), d.name, d.national)).toList();
    }

    private record Day(LocalDate date, String name, boolean national) {
    }

    private static Stream<Day> of(int year) {
        LocalDate easter = easter(year);
        return Stream.of(
                holiday(year, 1, 1, "Ano-Novo"),
                new Day(easter.minusDays(47), "Carnaval", true),
                new Day(easter.minusDays(2), "Sexta-feira Santa", true),
                new Day(easter, "Páscoa", false),
                holiday(year, 4, 21, "Tiradentes"),
                holiday(year, 5, 1, "Dia do Trabalho"),
                new Day(easter.plusDays(60), "Corpus Christi", true),
                holiday(year, 9, 7, "Independência"),
                holiday(year, 10, 12, "Nossa Senhora Aparecida"),
                holiday(year, 11, 2, "Finados"),
                holiday(year, 11, 15, "Proclamação da República"),
                holiday(year, 11, 20, "Consciência Negra"),
                holiday(year, 12, 25, "Natal"),
                date(year, 3, 8, "Dia da Mulher"),
                date(year, 3, 15, "Dia do Consumidor"),
                new Day(sunday(year, 5), "Dia das Mães", false),
                date(year, 6, 12, "Dia dos Namorados"),
                date(year, 6, 24, "São João"),
                new Day(sunday(year, 8), "Dia dos Pais", false),
                date(year, 9, 15, "Dia do Cliente"),
                date(year, 10, 12, "Dia das Crianças"),
                date(year, 10, 15, "Dia dos Professores"),
                new Day(LocalDate.of(year, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY)).plusDays(1),
                        "Black Friday", false));
    }

    private static Day holiday(int year, int month, int day, String name) {
        return new Day(LocalDate.of(year, month, day), name, true);
    }

    private static Day date(int year, int month, int day, String name) {
        return new Day(LocalDate.of(year, month, day), name, false);
    }

    /** O segundo domingo do mês. */
    private static LocalDate sunday(int year, int month) {
        return LocalDate.of(year, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY));
    }

    /** A Páscoa no calendário gregoriano, pela conta de Meeus. */
    static LocalDate easter(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }
}
