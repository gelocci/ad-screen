package br.com.locci.adscreen.ad.service;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Confere se o vídeo roda nas TVs e quanto ele dura, lendo só o índice do arquivo. */
final class Mp4 {

    static final int MAX_SECONDS = 60;

    private static final int MAX_INDEX = 16 * 1024 * 1024;
    private static final String UNREADABLE = "Este vídeo não roda na TV. Salve em MP4 (H.264) e envie de novo.";

    private Mp4() {
    }

    /** A duração em segundos. */
    static int seconds(InputStream in) throws IOException {
        try {
            byte[] index = index(in);
            // iPhone e câmeras novas gravam em HEVC, que muitas TVs não abrem
            String text = new String(index, StandardCharsets.ISO_8859_1);
            if (!text.contains("avc1") && !text.contains("avc3")) {
                throw new IllegalArgumentException(UNREADABLE);
            }
            double duration = duration(index);
            // a sobra de até um quarto de segundo é arredondamento de quem gravou
            int seconds = Math.max(1, (int) Math.ceil(duration - 0.25));
            if (duration <= 0) {
                throw new IllegalArgumentException(UNREADABLE);
            }
            if (seconds > MAX_SECONDS) {
                throw new IllegalArgumentException("O vídeo pode ter até " + MAX_SECONDS + " segundos.");
            }
            return seconds;
        } catch (EOFException e) {
            throw new IllegalArgumentException(UNREADABLE);
        }
    }

    /** O arquivo é uma fila de caixas: tamanho, nome de quatro letras e conteúdo. O índice é a caixa moov. */
    private static byte[] index(InputStream in) throws IOException {
        for (boolean first = true; ; first = false) {
            ByteBuffer header = read(in, 8);
            long size = Integer.toUnsignedLong(header.getInt());
            String name = StandardCharsets.ISO_8859_1.decode(header).toString();
            long content = size == 1 ? read(in, 8).getLong() - 16 : size - 8;
            if (content < 0 || first && !name.equals("ftyp")) {
                throw new IllegalArgumentException(UNREADABLE);
            }
            if (name.equals("moov")) {
                if (content > MAX_INDEX) {
                    throw new IllegalArgumentException(UNREADABLE);
                }
                return read(in, (int) content).array();
            }
            in.skipNBytes(content);
        }
    }

    private static double duration(byte[] index) {
        ByteBuffer boxes = ByteBuffer.wrap(index);
        while (boxes.remaining() >= 8) {
            int start = boxes.position();
            long size = Integer.toUnsignedLong(boxes.getInt());
            boolean header = boxes.getInt() == 0x6d766864; // mvhd
            if (size < 8 || start + size > index.length) {
                break;
            }
            if (header && size >= 40) {
                boolean longDates = index[start + 8] == 1;
                boxes.position(start + (longDates ? 28 : 20));
                long scale = Integer.toUnsignedLong(boxes.getInt());
                long length = longDates ? boxes.getLong() : Integer.toUnsignedLong(boxes.getInt());
                return scale == 0 ? 0 : (double) length / scale;
            }
            boxes.position((int) (start + size));
        }
        return 0;
    }

    private static ByteBuffer read(InputStream in, int count) throws IOException {
        byte[] data = in.readNBytes(count);
        if (data.length < count) {
            throw new EOFException();
        }
        return ByteBuffer.wrap(data);
    }
}
