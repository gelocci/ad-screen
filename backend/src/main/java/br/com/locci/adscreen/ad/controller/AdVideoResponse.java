package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.repository.AdVideoRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpRange;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Entrega o vídeo, inteiro ou só o trecho que o navegador pedir. Sem os trechos, Safari e várias TVs não tocam. */
@Component
class AdVideoResponse {

    private static final int PIECE = 1024 * 1024;

    private final AdVideoRepository videos;

    AdVideoResponse(AdVideoRepository videos) {
        this.videos = videos;
    }

    void write(UUID adId, String range, HttpServletResponse response) throws IOException {
        long size = videos.size(adId);
        if (size == 0) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        long start = 0;
        long end = size - 1;
        if (range != null) {
            try {
                List<HttpRange> asked = HttpRange.parseRanges(range);
                start = asked.getFirst().getRangeStart(size);
                end = asked.getFirst().getRangeEnd(size);
            } catch (IllegalArgumentException e) {
                start = size;
            }
            if (start > end) {
                response.setHeader("Content-Range", "bytes */" + size);
                response.sendError(HttpServletResponse.SC_REQUESTED_RANGE_NOT_SATISFIABLE);
                return;
            }
            response.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
            response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + size);
        }
        response.setContentType("video/mp4");
        response.setHeader("Accept-Ranges", "bytes");
        // o endereço leva a versão do vídeo
        response.setHeader("Cache-Control", "max-age=2592000, private");
        response.setContentLengthLong(end - start + 1);
        while (start <= end) {
            byte[] piece = videos.read(adId, start, (int) Math.min(PIECE, end - start + 1));
            if (piece.length == 0) {
                throw new IOException("O vídeo mudou no meio da leitura.");
            }
            response.getOutputStream().write(piece);
            start += piece.length;
        }
    }
}
