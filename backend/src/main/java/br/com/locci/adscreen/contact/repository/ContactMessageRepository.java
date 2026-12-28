package br.com.locci.adscreen.contact.repository;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContactMessageRepository extends JpaRepository<ContactMessage, UUID> {

    /** As que esperam resposta vêm antes; dentro de cada grupo, a mais nova primeiro. */
    List<ContactMessage> findTop200ByOrderByAnsweredAscCreatedAtDesc();

    long countByAnsweredFalse();

    Optional<ContactMessage> findFirstByAnsweredFalseOrderByCreatedAt();
}
