package br.com.locci.adscreen.weather;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Sugestões do campo de cidade. */
@RestController
public class CityController {

    private final Cities cities;

    public CityController(Cities cities) {
        this.cities = cities;
    }

    @GetMapping({"/admin/cities", "/platform/cities"})
    public List<String> search(@RequestParam String q) {
        return cities.search(q).stream().map(City::label).toList();
    }
}
