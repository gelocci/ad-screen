package br.com.locci.adscreen.weather;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/** Os municípios do Brasil, lidos de cities.csv. */
@Component
public class Cities {

    private final Map<String, City> byKey = new LinkedHashMap<>();

    public Cities() throws IOException {
        String csv = new ClassPathResource("cities.csv").getContentAsString(StandardCharsets.UTF_8);
        csv.lines().filter(line -> !line.startsWith("#")).forEach(line -> {
            String[] c = line.split(";");
            City city = new City(c[0], c[1], Double.parseDouble(c[2]), Double.parseDouble(c[3]));
            byKey.put(key(city.label()), city);
        });
    }

    /** Sem ligar para acento e maiúscula. */
    public Optional<City> find(String label) {
        return label == null ? Optional.empty() : Optional.ofNullable(byKey.get(key(label)));
    }

    /** As que começam com o texto vêm antes das que só o contêm. */
    public List<City> search(String text) {
        String wanted = key(text);
        if (wanted.length() < 2) {
            return List.of();
        }
        return Stream.concat(
                byKey.entrySet().stream().filter(e -> e.getKey().startsWith(wanted)),
                byKey.entrySet().stream().filter(e -> !e.getKey().startsWith(wanted) && e.getKey().contains(wanted))
        ).limit(12).map(Map.Entry::getValue).toList();
    }

    private static String key(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).strip().replaceAll("\\s*,\\s*", ", ");
    }
}
