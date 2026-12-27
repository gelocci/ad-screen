package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdImage;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.Optional;

final class AdImageResponse {

    private AdImageResponse() {
    }

    /** O endereço leva a versão da foto, então o navegador pode guardar por bastante tempo. */
    static ResponseEntity<byte[]> of(Optional<AdImage> image) {
        return image.map(i -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(i.getContentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                        .body(i.getData()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
