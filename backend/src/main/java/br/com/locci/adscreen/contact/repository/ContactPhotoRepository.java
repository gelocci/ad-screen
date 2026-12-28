package br.com.locci.adscreen.contact.repository;

import br.com.locci.adscreen.contact.entity.ContactPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ContactPhotoRepository extends JpaRepository<ContactPhoto, UUID> {

    /** Só o endereço da foto, sem carregar o arquivo. */
    interface Ref {
        UUID getId();
        UUID getMessageId();
    }

    List<Ref> findByMessageIdInOrderByPosition(Collection<UUID> messageIds);
}
