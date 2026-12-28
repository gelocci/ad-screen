package br.com.locci.adscreen.ad.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.io.InputStream;
import java.util.List;
import java.util.UUID;

/** Os vídeos dos anúncios, gravados e lidos aos pedaços para nunca ficarem inteiros na memória. */
@Repository
public class AdVideoRepository {

    private final JdbcTemplate jdbc;

    public AdVideoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(UUID adId, InputStream data, long size) {
        jdbc.update("INSERT INTO ad_video (ad_id, data) VALUES (?, ?) ON CONFLICT (ad_id) DO UPDATE SET data = excluded.data",
                statement -> {
                    statement.setObject(1, adId);
                    statement.setBinaryStream(2, data, size);
                });
    }

    public void delete(UUID adId) {
        jdbc.update("DELETE FROM ad_video WHERE ad_id = ?", adId);
    }

    /** Em bytes. Zero quando não há vídeo. */
    public long size(UUID adId) {
        List<Long> found = jdbc.queryForList("SELECT octet_length(data)::bigint FROM ad_video WHERE ad_id = ?", Long.class, adId);
        return found.isEmpty() ? 0 : found.getFirst();
    }

    /** Vazio se o vídeo foi trocado por um menor ou apagado no meio da leitura. */
    public byte[] read(UUID adId, long from, int count) {
        List<byte[]> found = jdbc.query("SELECT substring(data FROM ? FOR ?) FROM ad_video WHERE ad_id = ?",
                (row, n) -> row.getBytes(1), (int) from + 1, count, adId);
        return found.isEmpty() ? new byte[0] : found.getFirst();
    }
}
