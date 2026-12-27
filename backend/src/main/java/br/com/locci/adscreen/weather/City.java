package br.com.locci.adscreen.weather;

import java.time.ZoneId;

public record City(String name, String state, double latitude, double longitude) {

    /** Como a pessoa escolhe e como fica guardado na TV: "Campinas, SP". */
    public String label() {
        return name + ", " + state;
    }

    public ZoneId zone() {
        if (name.equals("Fernando de Noronha")) {
            return ZoneId.of("America/Noronha");
        }
        return ZoneId.of(switch (state) {
            case "AC" -> "America/Rio_Branco";
            case "AM", "RR", "RO", "MT", "MS" -> "America/Manaus";
            default -> "America/Sao_Paulo";
        });
    }
}
