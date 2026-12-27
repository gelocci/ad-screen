package br.com.locci.adscreen.team;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationInviteRepository extends JpaRepository<OrganizationInvite, UUID> {

    Optional<OrganizationInvite> findByTokenHash(String tokenHash);

    Optional<OrganizationInvite> findByIdAndOrganization_Id(UUID id, UUID organizationId);

    List<OrganizationInvite> findByOrganization_IdOrderByName(UUID organizationId);

    boolean existsByOrganization_IdAndEmail(UUID organizationId, String email);

    /** Pergunta ao banco, sem passar pelo que a transação já leu. */
    @Query("select count(i) > 0 from OrganizationInvite i where i.id = :id")
    boolean stillExists(UUID id);

    long countByOrganization_Id(UUID organizationId);
}
