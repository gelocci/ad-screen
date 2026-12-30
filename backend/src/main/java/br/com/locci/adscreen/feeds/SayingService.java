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
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** As frases, as curiosidades e as perguntas do quiz do AdScreen, que ficam em resources/sayings. Quem escolhe a do dia é o ad.js. */
@Service
public class SayingService {

    private final List<Saying> phrases;
    private final List<Saying> trivia;
    private final List<Question> quiz;

    public SayingService(JsonMapper mapper) throws IOException {
        this.phrases = read(mapper, "sayings/phrases.json", Saying[].class, Saying::group);
        this.trivia = read(mapper, "sayings/trivia.json", Saying[].class, Saying::group);
        this.quiz = read(mapper, "sayings/quiz.json", Question[].class, Question::group);
    }

    public List<Saying> phrases() {
        return phrases;
    }

    public List<Saying> trivia() {
        return trivia;
    }

    public List<Question> quiz() {
        return quiz;
    }

    private static <T> List<T> read(JsonMapper mapper, String file, Class<T[]> type, Function<T, String> group) throws IOException {
        try (InputStream in = new ClassPathResource(file).getInputStream()) {
            return mixed(Stream.of(mapper.readValue(in, type))
                    .collect(Collectors.groupingBy(group, LinkedHashMap::new, Collectors.toList())));
        }
    }

    /** Uma de cada assunto por vez, para o assunto mudar de um dia para o outro. */
    private static <T> List<T> mixed(Map<String, List<T>> groups) {
        Collection<List<T>> lists = groups.values();
        List<T> all = new ArrayList<>();
        for (int i = 0; i < lists.stream().mapToInt(List::size).max().orElse(0); i++) {
            for (List<T> list : lists) {
                if (i < list.size()) {
                    all.add(list.get(i));
                }
            }
        }
        return List.copyOf(all);
    }
}
