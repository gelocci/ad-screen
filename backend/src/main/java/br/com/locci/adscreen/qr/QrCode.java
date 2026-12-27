package br.com.locci.adscreen.qr;

import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;

/** O QR code como desenho SVG: o lado, em quadradinhos, e o path dos escuros. */
public record QrCode(int size, String path) {

    public static QrCode of(String text) {
        try {
            ByteMatrix matrix = Encoder.encode(text, ErrorCorrectionLevel.M).getMatrix();
            StringBuilder path = new StringBuilder();
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    int start = x;
                    while (x < matrix.getWidth() && matrix.get(x, y) == 1) x++;
                    if (x > start) {
                        path.append('M').append(start).append(' ').append(y)
                                .append('h').append(x - start).append("v1h-").append(x - start).append('z');
                    }
                }
            }
            return new QrCode(matrix.getWidth(), path.toString());
        } catch (WriterException e) {
            throw new IllegalArgumentException("Não consegui fazer o QR code desse endereço.", e);
        }
    }
}
