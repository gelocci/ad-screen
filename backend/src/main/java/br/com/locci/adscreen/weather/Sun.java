package br.com.locci.adscreen.weather;

import java.time.LocalDate;
import java.time.LocalTime;

import static java.lang.Math.acos;
import static java.lang.Math.cos;
import static java.lang.Math.sin;
import static java.lang.Math.tan;
import static java.lang.Math.toDegrees;
import static java.lang.Math.toRadians;

/** Quando o sol nasce e se põe, em minutos do dia, na hora do lugar. A conta é a da NOAA e erra por um ou dois minutos. */
public record Sun(int rise, int set) {

    /** A borda de cima do sol no horizonte, com o desvio da luz no ar. */
    private static final double HORIZON = toRadians(90.833);

    public static Sun of(City city, LocalDate date) {
        double year = 2 * Math.PI / date.lengthOfYear() * (date.getDayOfYear() - 1);
        double delay = 229.18 * (0.000075 + 0.001868 * cos(year) - 0.032077 * sin(year) - 0.014615 * cos(2 * year) - 0.040849 * sin(2 * year));
        double tilt = 0.006918 - 0.399912 * cos(year) + 0.070257 * sin(year) - 0.006758 * cos(2 * year) + 0.000907 * sin(2 * year)
                - 0.002697 * cos(3 * year) + 0.00148 * sin(3 * year);
        double latitude = toRadians(city.latitude());
        double half = toDegrees(acos(cos(HORIZON) / (cos(latitude) * cos(tilt)) - tan(latitude) * tan(tilt))); // no Brasil o sol nasce todo dia
        double noon = 720 - 4 * city.longitude() - delay
                + city.zone().getRules().getOffset(date.atTime(LocalTime.NOON)).getTotalSeconds() / 60.0;
        return new Sun((int) Math.round(noon - 4 * half), (int) Math.round(noon + 4 * half));
    }
}
