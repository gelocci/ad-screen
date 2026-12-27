package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface PointRequestRepository extends JpaRepository<PointRequest, UUID> {

    /** Quanto a mensalidade da organização já subiu por conta desta pessoa. */
    @Query("select coalesce(sum(r.addedCents), 0) from PointRequest r where r.organization.id = :organizationId and r.requestedBy = :userId")
    long addedBy(UUID organizationId, UUID userId);

    List<PointRequest> findTop20ByOrderByCreatedAtDesc();

    List<PointRequest> findTop12ByOrganization_IdAndPaidWithIsNotNullOrderByCreatedAtDesc(UUID organizationId);
}
