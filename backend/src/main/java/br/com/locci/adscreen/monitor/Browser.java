package br.com.locci.adscreen.monitor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** O nome que se reconhece, no lugar do texto comprido que o navegador manda. */
public final class Browser {

    private static final Pattern TIZEN = Pattern.compile("Tizen (\\d+)");
    private static final Pattern WEBOS = Pattern.compile("Web0S|webOS", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANDROID = Pattern.compile("Android (\\d+)");
    private static final Pattern VERSION = Pattern.compile("(Edg|OPR|SamsungBrowser|Firefox|Chrome|Version)/(\\d+)");

    private Browser() {
    }

    public static String nameOf(String agent) {
        if (agent == null || agent.isBlank()) return "não identificado";
        Matcher tizen = TIZEN.matcher(agent);
        if (tizen.find() && !agent.contains("Mobile")) return "Samsung Tizen " + tizen.group(1);
        if (WEBOS.matcher(agent).find()) return "LG webOS";
        String program = program(agent);
        if (agent.contains("AFT")) return "Fire TV" + (program == null ? "" : ", " + program);
        String system = system(agent);
        return program == null ? system == null ? "outro" : system : system == null ? program : program + " no " + system;
    }

    /** "Celular, Chrome", para a lista de entradas. */
    public static String deviceOf(String agent) {
        if (agent == null || agent.isBlank()) return "Aparelho não identificado";
        String program = program(agent);
        String kind = agent.contains("iPad") || agent.contains("Android") && !agent.contains("Mobile") ? "Tablet"
                : agent.contains("iPhone") || agent.contains("Mobile") ? "Celular" : "Computador";
        return kind + (program == null ? "" : ", " + program.replaceAll(" \\d+$", ""));
    }

    private static String program(String agent) {
        String name = null;
        String version = null;
        Matcher m = VERSION.matcher(agent);
        while (m.find()) {
            String found = switch (m.group(1)) {
                case "Edg" -> "Edge";
                case "OPR" -> "Opera";
                case "SamsungBrowser" -> "Samsung Internet";
                case "Version" -> agent.contains("Safari") && !agent.contains("Android") ? "Safari" : null;
                default -> m.group(1);
            };
            // Edge, Opera e Samsung também dizem que são Chrome: vale o nome mais específico
            if (found == null || name != null && found.equals("Chrome")) continue;
            name = found;
            version = m.group(2);
        }
        return name == null ? null : name + " " + version;
    }

    private static String system(String agent) {
        Matcher android = ANDROID.matcher(agent);
        if (android.find()) return "Android " + android.group(1);
        if (agent.contains("iPhone") || agent.contains("iPad")) return "iOS";
        if (agent.contains("Windows")) return "Windows";
        if (agent.contains("Mac OS X")) return "Mac";
        return agent.contains("Linux") ? "Linux" : null;
    }
}
