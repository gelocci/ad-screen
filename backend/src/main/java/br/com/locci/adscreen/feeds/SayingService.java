package br.com.locci.adscreen.feeds;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** As frases e as curiosidades do AdScreen, que ficam em resources/sayings. Quem escolhe a do dia é o ad.js. */
@Service
public class SayingService {

    private final List<Saying> phrases;
    private final List<Saying> trivia;

    public SayingService(JsonMapper mapper) throws IOException {
        this.phrases = read(mapper, "sayings/phrases.json");
        this.trivia = read(mapper, "sayings/trivia.json");
    }

    public List<Saying> phrases() {
        return phrases;
    }

    public List<Saying> trivia() {
        return trivia;
    }

    private static List<Saying> read(JsonMapper mapper, String file) throws IOException {
        try (InputStream in = new ClassPathResource(file).getInputStream()) {
            return mixed(Stream.of(mapper.readValue(in, Saying[].class))
                    .collect(Collectors.groupingBy(Saying::group, LinkedHashMap::new, Collectors.toList())));
        }
    }

    /** Uma de cada assunto por vez, para o assunto mudar de um dia para o outro. */
    private static List<Saying> mixed(Map<String, List<Saying>> groups) {
        Collection<List<Saying>> lists = groups.values();
        List<Saying> all = new ArrayList<>();
        for (int i = 0; i < lists.stream().mapToInt(List::size).max().orElse(0); i++) {
            for (List<Saying> list : lists) {
                if (i < list.size()) {
                    all.add(list.get(i));
                }
            }
        }
        return List.copyOf(all);
    }
}
