package br.com.locci.adscreen.ad.repository;

import br.com.locci.adscreen.ad.entity.Ad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdRepository extends JpaRepository<Ad, UUID> {

    List<Ad> findByOrganization_IdOrderByCreatedAtDesc(UUID organizationId);

    long countByOrganization_Id(UUID organizationId);

    List<Ad> findAllByOrderByCreatedAtDesc();
}
