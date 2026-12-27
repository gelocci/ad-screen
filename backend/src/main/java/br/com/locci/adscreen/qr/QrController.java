package br.com.locci.adscreen.qr;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** O QR code das prévias, enquanto a pessoa digita. */
@RestController
public class QrController {

    @GetMapping({"/admin/qr", "/platform/qr"})
    public ResponseEntity<QrCode> preview(@RequestParam String link) {
        try {
            String address = Links.normalize(link);
            return address == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(QrCode.of(address));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.noContent().build();
        }
    }
}
