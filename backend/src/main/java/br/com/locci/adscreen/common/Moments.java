package br.com.locci.adscreen.common;

import java.time.*;
import java.time.format.DateTimeFormatter;

/** Datas e horas do jeito que se fala: "14h32", "ontem, às 9h", "26/12, às 14h05". */
public final class Moments {

    private Moments() {
    }

    /** Hoje, só a hora. */
    public static String since(ZonedDateTime moment, LocalDate today) {
        LocalDate day = moment.toLocalDate();
        return day.equals(today) ? hour(moment.toLocalTime()) : day(day, today) + ", " + at(moment.toLocalTime());
    }

    public static String day(LocalDate day, LocalDate today) {
        return day.equals(today) ? "hoje" : day.equals(today.minusDays(1)) ? "ontem"
                : day.format(DateTimeFormatter.ofPattern(day.getYear() == today.getYear() ? "dd/MM" : "dd/MM/yyyy"));
    }

    /** Para começar uma linha: "Hoje, 14h32". */
    public static String when(ZonedDateTime moment, LocalDate today) {
        String day = day(moment.toLocalDate(), today);
        return Character.toUpperCase(day.charAt(0)) + day.substring(1) + ", " + hour(moment.toLocalTime());
    }

    /** "às 9h", "à 1h". */
    public static String at(LocalTime time) {
        return (time.getHour() < 2 ? "à " : "às ") + hour(time);
    }

    public static String hour(LocalTime time) {
        return time.getHour() + "h" + (time.getMinute() == 0 ? "" : "%02d".formatted(time.getMinute()));
    }

    /** "18 min", "1h12", "3 dias". */
    public static String took(Duration time) {
        long minutes = Math.max(1, time.toMinutes());
        if (minutes < 60) return minutes + " min";
        if (minutes < 48 * 60) return minutes / 60 + "h" + (minutes % 60 == 0 ? "" : "%02d".formatted(minutes % 60));
        return minutes / (24 * 60) + " dias";
    }
}
