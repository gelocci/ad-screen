package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PaymentCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentCardRepository extends JpaRepository<PaymentCard, UUID> {

    List<PaymentCard> findByOrganization_IdOrderByCreatedAt(UUID organizationId);
}
