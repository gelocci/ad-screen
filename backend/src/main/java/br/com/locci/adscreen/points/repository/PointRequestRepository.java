package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PointRequestRepository extends JpaRepository<PointRequest, UUID> {

    /** Quanto esta pessoa já gastou nesta organização desde um momento. */
    @Query("select coalesce(sum(r.addedCents), 0) from PointRequest r where r.organization.id = :organizationId and r.requestedBy = :userId and r.createdAt >= :since")
    long spentBy(UUID organizationId, UUID userId, Instant since);

    /** Quanto as organizações contrataram desde um momento. */
    @Query("select coalesce(sum(r.addedCents), 0) from PointRequest r where r.createdAt >= :since")
    long soldSince(Instant since);

    List<PointRequest> findTop20ByOrderByCreatedAtDesc();

    List<PointRequest> findTop12ByOrganization_IdAndPaidWithIsNotNullOrderByCreatedAtDesc(UUID organizationId);
}
