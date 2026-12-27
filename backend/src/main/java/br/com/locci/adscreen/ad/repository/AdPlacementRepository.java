package br.com.locci.adscreen.ad.repository;

import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.entity.PlacementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AdPlacementRepository extends JpaRepository<AdPlacement, UUID> {

    List<AdPlacement> findByAd_IdOrderByCreatedAt(UUID adId);

    List<AdPlacement> findByAd_IdIn(Collection<UUID> adIds);

    List<AdPlacement> findByScreen_IdAndStatusOrderByPosition(UUID screenId, PlacementStatus status);

    List<AdPlacement> findByScreen_Organization_IdAndStatusOrderByCreatedAt(UUID organizationId, PlacementStatus status);

    boolean existsByAd_IdAndScreen_Id(UUID adId, UUID screenId);

    boolean existsByScreen_Organization_IdAndStatus(UUID organizationId, PlacementStatus status);

    @Query("select coalesce(max(p.position), 0) from AdPlacement p where p.screen.id = :screenId")
    int lastPosition(UUID screenId);
}
