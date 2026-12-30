package br.com.locci.adscreen.common;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/** Um id em base 64, para o QR code do endereço ter menos quadradinhos. */
public final class ShortId {

    /** O do anúncio que ainda não foi salvo: a prévia tem um QR code, mas ele não leva a nada. */
    public static final UUID UNSAVED = new UUID(0, 0);

    private ShortId() {
    }

    public static String of(UUID id) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteBuffer.allocate(16)
                .putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array());
    }

    public static boolean isUnsaved(String code) {
        return read(code).filter(UNSAVED::equals).isPresent();
    }

    /** Vazio quando não é um código nosso. */
    public static Optional<UUID> read(String code) {
        try {
            ByteBuffer bytes = ByteBuffer.wrap(Base64.getUrlDecoder().decode(code));
            return bytes.remaining() == 16 ? Optional.of(new UUID(bytes.getLong(), bytes.getLong())) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
