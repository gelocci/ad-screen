package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointRequestRepository extends JpaRepository<PointRequest, UUID> {

    List<PointRequest> findByStatusOrderByCreatedAt(PointRequest.Status status);

    Optional<PointRequest> findFirstByOrganization_IdOrderByCreatedAtDesc(UUID organizationId);

    Optional<PointRequest> findByOrganization_IdAndStatus(UUID organizationId, PointRequest.Status status);

    @Query("select r.organization.id from PointRequest r where r.id = :id")
    Optional<UUID> findOrganizationId(UUID id);

    long countByStatus(PointRequest.Status status);
}
