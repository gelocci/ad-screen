package br.com.locci.adscreen.ad.controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.zip.CRC32;

/** Muda quando os arquivos que a TV carrega mudam, para as TVs ligadas recarregarem sozinhas depois de um deploy. */
@Component
public class PlayerVersion {

    private final String version;

    public PlayerVersion() throws IOException {
        CRC32 crc = new CRC32();
        for (String file : List.of("static/js/premium.js", "static/js/ad.js", "static/js/tv.js", "static/css/ad.css", "static/css/premium.css", "static/css/tv.css",
                "templates/tv/player.html")) {
            crc.update(new ClassPathResource(file).getContentAsByteArray());
        }
        version = Long.toHexString(crc.getValue());
    }

    public String get() {
        return version;
    }
}
