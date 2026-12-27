package br.com.locci.adscreen.ad.repository;

import br.com.locci.adscreen.ad.entity.AdArtPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdArtPhotoRepository extends JpaRepository<AdArtPhoto, UUID> {

    Optional<AdArtPhoto> findByIdAndAdId(UUID id, UUID adId);

    /** Só os ids, sem carregar as fotos. */
    @Query("select p.id from AdArtPhoto p where p.adId = :adId")
    List<UUID> idsOf(UUID adId);

    @Modifying
    @Query("delete from AdArtPhoto p where p.id in :ids")
    void deleteAllOf(List<UUID> ids);
}
