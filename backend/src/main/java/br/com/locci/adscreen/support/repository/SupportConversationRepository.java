package br.com.locci.adscreen.support.repository;

import br.com.locci.adscreen.support.entity.SupportConversation;
import br.com.locci.adscreen.support.entity.SupportConversation.Status;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SupportConversationRepository extends JpaRepository<SupportConversation, UUID> {

    Optional<SupportConversation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SupportConversation c where c.tokenHash = :tokenHash")
    Optional<SupportConversation> findByTokenHashForUpdate(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from SupportConversation c where c.id = :id")
    Optional<SupportConversation> findForUpdate(UUID id);

    List<SupportConversation> findByStatusOrderByUpdatedAt(Status status);

    List<SupportConversation> findTop50ByStatusNotOrderByUpdatedAtDesc(Status status);

    long countByStatus(Status status);
}
