package br.com.locci.adscreen.common;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

public final class PhotoType {

    private static final long MAX_PIXELS = 40_000_000;

    private PhotoType() {
    }

    /** Confere o conteúdo do arquivo, sem confiar no nome nem no tipo informado pelo navegador. */
    public static String detect(byte[] data) {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (readers.hasNext()) {
                ImageReader reader = readers.next();
                try {
                    reader.setInput(input);
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                    if ((format.equals("jpeg") || format.equals("png")) && pixels <= MAX_PIXELS) {
                        return "image/" + format;
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException e) {
            // cai no erro abaixo
        }
        throw new IllegalArgumentException("Envie uma foto em JPG ou PNG.");
    }
}
