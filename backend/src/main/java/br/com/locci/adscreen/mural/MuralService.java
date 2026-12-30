package br.com.locci.adscreen.mural;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.common.PhotoType;
import br.com.locci.adscreen.common.ShortId;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.qr.QrCode;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** As fotos e os recados: quem lê o QR code na TV manda pelo celular, sem login, e nada aparece sem aprovação. */
@Service
@Transactional
public class MuralService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final int MAX_WAITING = 100;
    private static final int MAX_ON_TV = 60;
    private static final int MAX_PHOTO = 3 * 1024 * 1024;

    private final JdbcClient jdbc;
    private final AdService adService;
    private final OrganizationAddress address;

    public MuralService(JdbcClient jdbc, AdService adService, OrganizationAddress address) {
        this.jdbc = jdbc;
        this.adService = adService;
        this.address = address;
    }

    /** O que o celular mostra. closed: o anúncio já saiu do ar. */
    public record Invite(String title, boolean photos, boolean messages, boolean closed) {
    }

    /** Uma foto, um recado ou os dois. photo é o endereço dela. */
    public record Post(UUID id, String photo, String text, String name, boolean approved) {
    }

    @Transactional(readOnly = true)
    public Invite invite(String code) {
        Ad ad = find(code);
        AdArt.Mural mural = muralOf(ad);
        return new Invite(mural.title(), mural.photos(), mural.messages(), ad.hasEnded(LocalDateTime.now(BRASILIA)));
    }

    public void send(String code, byte[] photo, String text, String name) {
        Ad ad = find(code);
        Invite invite = invite(code);
        if (invite.closed()) {
            throw new IllegalArgumentException("O envio já acabou.");
        }
        byte[] picture = invite.photos() && photo != null && photo.length > 0 ? photo : null;
        String message = invite.messages() ? clean(text, 120) : null;
        if (picture == null && message == null) {
            throw new IllegalArgumentException(!invite.messages() ? "Escolha uma foto." : invite.photos() ? "Escolha uma foto ou escreva um recado." : "Escreva um recado.");
        }
        if (picture != null && picture.length > MAX_PHOTO) {
            throw new IllegalArgumentException("A foto pode ter até 3 MB.");
        }
        String type = picture == null ? null : PhotoType.detect(picture);
        if (count(ad.getId(), "approved_at IS NULL") >= MAX_WAITING) {
            throw new IllegalArgumentException("Chegou muita coisa de uma vez. Tente mais tarde.");
        }
        jdbc.sql("INSERT INTO mural_post (id, ad_id, content_type, photo, message, author) VALUES (?, ?, ?, ?, ?, ?)")
                .params(UUID.randomUUID(), ad.getId(), type, picture, message, clean(name, 30)).update();
    }

    /** Os que esperam aprovação, do mais antigo para o mais novo, e depois os que estão na TV. */
    @Transactional(readOnly = true)
    public List<Post> all(UUID adId) {
        return jdbc.sql("""
                        SELECT id, photo IS NOT NULL AS pictured, message, author, approved_at IS NOT NULL AS approved FROM mural_post
                        WHERE ad_id = ? ORDER BY approved_at DESC NULLS FIRST, sent_at""").param(adId)
                .query((row, n) -> new Post(row.getObject("id", UUID.class),
                        row.getBoolean("pictured") ? "/admin/ads/" + adId + "/posts/" + row.getString("id") : null,
                        row.getString("message"), row.getString("author"), row.getBoolean("approved"))).list();
    }

    /** Os aprovados, do jeito que o anúncio pede agora: ele pode ter passado a mostrar só fotos ou só recados. base é onde ficam as fotos. */
    @Transactional(readOnly = true)
    public List<Post> onTv(Ad ad, String base) {
        AdArt.Mural mural = muralOf(ad);
        return all(ad.getId()).stream().filter(Post::approved)
                .map(p -> new Post(p.id(), mural.photos() && p.photo() != null ? base + "/" + ad.getId() + "/posts/" + p.id() : null,
                        mural.messages() ? p.text() : null, p.name(), true))
                .filter(p -> p.photo() != null || p.text() != null).toList();
    }

    /** Quantos esperam aprovação. Zero nos anúncios sem fotos e recados. */
    @Transactional(readOnly = true)
    public int waiting(Ad ad) {
        return ad.getArt() == null || ad.getArt().mural().isEmpty() ? 0 : count(ad.getId(), "approved_at IS NULL");
    }

    public void approve(UUID adId, UUID postId) {
        if (count(adId, "approved_at IS NOT NULL") >= MAX_ON_TV) {
            throw new IllegalArgumentException("Já tem " + MAX_ON_TV + " na TV. Tire algum antes de aprovar outro.");
        }
        jdbc.sql("UPDATE mural_post SET approved_at = now() WHERE id = ? AND ad_id = ? AND approved_at IS NULL").params(postId, adId).update();
    }

    public void remove(UUID adId, UUID postId) {
        jdbc.sql("DELETE FROM mural_post WHERE id = ? AND ad_id = ?").params(postId, adId).update();
    }

    /** A foto não muda, então o navegador pode guardar. approved: só se ela já pode aparecer na TV. */
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> photo(UUID adId, UUID postId, boolean approved) {
        return jdbc.sql("SELECT content_type, photo FROM mural_post WHERE id = ? AND ad_id = ? AND photo IS NOT NULL AND (approved_at IS NOT NULL OR NOT ?)")
                .params(postId, adId, approved)
                .query((row, n) -> ResponseEntity.ok().contentType(MediaType.parseMediaType(row.getString("content_type")))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate()).body(row.getBytes("photo")))
                .optional().orElseGet(() -> ResponseEntity.notFound().build());
    }

    public QrCode qr(UUID adId) {
        return QrCode.of(address.main() + "/send/" + ShortId.of(adId));
    }

    private int count(UUID adId, String state) {
        return jdbc.sql("SELECT count(*) FROM mural_post WHERE ad_id = ? AND " + state).param(adId).query(Integer.class).single();
    }

    private Ad find(String code) {
        return adService.findAd(ShortId.read(code).orElseThrow(MuralService::gone));
    }

    private static AdArt.Mural muralOf(Ad ad) {
        return Optional.ofNullable(ad.getArt()).flatMap(AdArt::mural).orElseThrow(MuralService::gone);
    }

    private static NoSuchElementException gone() {
        return new NoSuchElementException("Este endereço não recebe mais fotos e recados.");
    }

    /** Uma linha só, sem os caracteres que não aparecem. Nulo quando não sobra nada. */
    private static String clean(String text, int most) {
        String line = text == null ? "" : text.replaceAll("[\\p{Cntrl}\\s\\u2028\\u2029\\u202A-\\u202E\\u2066-\\u2069]+", " ").strip();
        if (line.length() > most) {
            throw new IllegalArgumentException(most > 30 ? "O recado pode ter até " + most + " letras." : "O nome pode ter até " + most + " letras.");
        }
        return line.isEmpty() ? null : line;
    }
}
