package br.com.locci.adscreen.feeds;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Os campos de uma API, enquanto a pessoa monta o texto. Por POST, para o endereço não ficar nos registros. */
@RestController
public class ApiController {

    private final ApiService apis;

    public ApiController(ApiService apis) {
        this.apis = apis;
    }

    @PostMapping({"/admin/api-fields", "/platform/api-fields"})
    public ResponseEntity<Map<String, String>> fields(@RequestParam String address) {
        try {
            return ResponseEntity.ok(apis.read(address));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.unprocessableEntity().contentType(MediaType.APPLICATION_JSON).body(Map.of("error", e.getMessage()));
        }
    }
}
