package br.com.locci.adscreen.support.repository;

import br.com.locci.adscreen.support.entity.SupportMessage;
import br.com.locci.adscreen.support.entity.SupportMessage.Author;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {

    List<SupportMessage> findByConversationIdAndIdGreaterThanOrderById(UUID conversationId, long after);

    long countByConversationIdAndAuthor(UUID conversationId, Author author);
}
