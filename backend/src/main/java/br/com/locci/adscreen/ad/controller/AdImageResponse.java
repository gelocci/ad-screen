package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdArtPhoto;
import br.com.locci.adscreen.ad.entity.AdImage;
import br.com.locci.adscreen.ad.entity.AdItemImage;
import br.com.locci.adscreen.organization.entity.OrganizationLogo;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.Optional;

final class AdImageResponse {

    private AdImageResponse() {
    }

    static ResponseEntity<byte[]> of(Optional<AdImage> image) {
        return image.map(i -> found(i.getContentType(), i.getData())).orElseGet(AdImageResponse::missing);
    }

    static ResponseEntity<byte[]> ofItem(Optional<AdItemImage> image) {
        return image.map(i -> found(i.getContentType(), i.getData())).orElseGet(AdImageResponse::missing);
    }

    static ResponseEntity<byte[]> ofArt(Optional<AdArtPhoto> photo) {
        return photo.map(i -> found(i.getContentType(), i.getData())).orElseGet(AdImageResponse::missing);
    }

    static ResponseEntity<byte[]> ofLogo(Optional<OrganizationLogo> logo) {
        return logo.map(i -> found(i.getContentType(), i.getData())).orElseGet(AdImageResponse::missing);
    }

    /** O endereço leva a versão da foto, então o navegador pode guardar por bastante tempo. */
    private static ResponseEntity<byte[]> found(String contentType, byte[] data) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                .body(data);
    }

    private static ResponseEntity<byte[]> missing() {
        return ResponseEntity.notFound().build();
    }
}
