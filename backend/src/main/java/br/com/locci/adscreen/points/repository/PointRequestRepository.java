package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointRequestRepository extends JpaRepository<PointRequest, UUID> {

    /** Quanto esta pessoa já gastou nesta organização desde um momento, com o que ela ainda pode pagar. */
    @Query("""
            select coalesce(sum(r.addedCents), 0) from PointRequest r
            where r.organization.id = :organizationId and r.requestedBy = :userId and r.createdAt >= :since
              and (r.status = APPROVED or r.status = PENDING and r.expiresAt > :now)""")
    long spentBy(UUID organizationId, UUID userId, Instant since, Instant now);

    /** Quanto as organizações pagaram desde um momento. */
    @Query("select coalesce(sum(r.addedCents), 0) from PointRequest r where r.status = APPROVED and r.createdAt >= :since")
    long soldSince(Instant since);

    List<PointRequest> findTop20ByStatusOrderByCreatedAtDesc(PointRequest.Status status);

    /** O que a organização pagou, o cartão que não passou e o Pix que ainda dá para pagar. */
    @Query("""
            select r from PointRequest r where r.organization.id = :organizationId and r.paidWith is not null
              and (r.status <> PENDING or r.expiresAt > :now) order by r.createdAt desc limit 12""")
    List<PointRequest> findPayments(UUID organizationId, Instant now);

    @Query("select r from PointRequest r where r.organization.id = :organizationId and r.status = PENDING and r.expiresAt > :now order by r.createdAt desc")
    List<PointRequest> findWaiting(UUID organizationId, Instant now);

    /** Se alguma destas TVs foi paga desde um momento. */
    @Query("""
            select count(r) > 0 from PointRequest r join r.screens s
            where r.organization.id = :organizationId and r.status = APPROVED and r.updatedAt >= :since and s in :screens""")
    boolean isAnyPaidSince(UUID organizationId, Collection<UUID> screens, Instant since);

    @Query("select r.organization.id from PointRequest r where r.id = :id")
    Optional<UUID> findOrganizationId(UUID id);

    Optional<PointRequest> findByIdAndOrganization_Id(UUID id, UUID organizationId);
}
