package br.com.locci.adscreen.screen.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScreenRepository extends JpaRepository<Screen, UUID> {

    List<Screen> findByOrganization_Id(UUID organizationId);

    List<Screen> findByOrganization_IdAndStatus(UUID organizationId, ScreenStatus status);

    @Query("""
        select s from Screen s join fetch s.organization o
        where s.status = br.com.locci.adscreen.screen.entity.ScreenStatus.ACTIVE
          and (o.id = :organizationId or s.acceptsThirdParty = true)
        order by case when o.id = :organizationId then 0 else 1 end, o.name, s.name
    """)
    List<Screen> findAvailableFor(UUID organizationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AdPlacement p where p.screen.id = :screenId")
    void deletePlacements(UUID screenId);

    boolean existsByOrganization_IdAndAcceptsThirdPartyTrue(UUID organizationId);

    long countBy();

    long countByStatus(ScreenStatus status);

    long countByOrganization_Id(UUID organizationId);

    long countByOrganization_IdAndStatus(UUID organizationId, ScreenStatus status);
}
