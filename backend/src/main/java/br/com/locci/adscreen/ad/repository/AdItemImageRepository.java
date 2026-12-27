package br.com.locci.adscreen.ad.repository;

import br.com.locci.adscreen.ad.entity.AdItemImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdItemImageRepository extends JpaRepository<AdItemImage, UUID> {
}
