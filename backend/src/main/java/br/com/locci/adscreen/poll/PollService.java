package br.com.locci.adscreen.poll;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.qr.QrCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** As enquetes dos anúncios: quem lê o QR code na TV vota no celular, sem login. */
@Service
@Transactional
public class PollService {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final JdbcClient jdbc;
    private final AdService adService;
    private final OrganizationAddress address;

    public PollService(JdbcClient jdbc, AdService adService, OrganizationAddress address) {
        this.jdbc = jdbc;
        this.adService = adService;
        this.address = address;
    }

    /** O que o celular mostra. mine é a resposta deste celular, nula antes de votar. closed: o anúncio já saiu do ar. */
    public record Ballot(String question, List<String> answers, Map<String, Integer> votes, String mine, boolean closed) {
    }

    @Transactional(readOnly = true)
    public Ballot ballot(String code, UUID voter) {
        Ad ad = find(code);
        AdArt.Poll poll = pollOf(ad);
        String mine = voter == null ? null : jdbc.sql("SELECT answer FROM poll_vote WHERE ad_id = ? AND question = ? AND voter = ?")
                .params(ad.getId(), key(poll.question()), voter).query(String.class).optional().filter(poll.answers()::contains).orElse(null);
        return new Ballot(poll.question(), poll.answers(), votes(ad), mine, ad.hasEnded(LocalDateTime.now(BRASILIA)));
    }

    /** Quem já votou só muda de voto se a resposta dele saiu da enquete. */
    public Ballot vote(String code, UUID voter, String answer) {
        Ballot now = ballot(code, voter);
        if (now.closed()) {
            throw new IllegalArgumentException("A enquete já acabou.");
        }
        if (!now.answers().contains(answer)) {
            throw new IllegalArgumentException("A enquete mudou. Escolha de novo.");
        }
        if (now.mine() == null) {
            jdbc.sql("""
                    INSERT INTO poll_vote (ad_id, question, voter, answer) VALUES (?, ?, ?, ?)
                    ON CONFLICT (ad_id, question, voter) DO UPDATE SET answer = excluded.answer, voted_at = now()
                    WHERE NOT poll_vote.answer = ANY (string_to_array(?, '|'))""")
                    .params(idOf(code), key(now.question()), voter, answer, String.join("|", now.answers())).update();
        }
        return ballot(code, voter);
    }

    /** Os votos de cada resposta que está na enquete agora, na ordem dela. */
    @Transactional(readOnly = true)
    public Map<String, Integer> votes(Ad ad) {
        AdArt.Poll poll = pollOf(ad);
        Map<String, Integer> votes = new LinkedHashMap<>();
        poll.answers().forEach(a -> votes.put(a, 0));
        jdbc.sql("SELECT answer, count(*) AS votes FROM poll_vote WHERE ad_id = ? AND question = ? GROUP BY answer").params(ad.getId(), key(poll.question()))
                .query((row, n) -> Map.entry(row.getString("answer"), row.getInt("votes"))).list()
                .forEach(e -> votes.computeIfPresent(e.getKey(), (answer, none) -> e.getValue()));
        return votes;
    }

    public void clear(UUID adId) {
        jdbc.sql("DELETE FROM poll_vote WHERE ad_id = ?").param(adId).update();
    }

    /** O endereço de votar. O id vai em base 64, para o QR code ter menos quadradinhos. */
    public QrCode qr(UUID adId) {
        return QrCode.of(address.main() + "/vote/" + code(adId));
    }

    static String code(UUID id) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteBuffer.allocate(16)
                .putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array());
    }

    private static UUID idOf(String code) {
        try {
            ByteBuffer bytes = ByteBuffer.wrap(Base64.getUrlDecoder().decode(code));
            if (bytes.remaining() == 16) {
                return new UUID(bytes.getLong(), bytes.getLong());
            }
        } catch (IllegalArgumentException e) { // não é um código nosso
        }
        throw gone();
    }

    private Ad find(String code) {
        return adService.findAd(idOf(code));
    }

    private static AdArt.Poll pollOf(Ad ad) {
        return Optional.ofNullable(ad.getArt()).flatMap(AdArt::poll).orElseThrow(PollService::gone);
    }

    private static NoSuchElementException gone() {
        return new NoSuchElementException("Esta enquete não existe mais.");
    }

    private static String key(String question) {
        String plain = Normalizer.normalize(question, Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
        return plain.isEmpty() ? question : plain;
    }
}
