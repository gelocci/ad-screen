package br.com.locci.adscreen.ad.repository;

import br.com.locci.adscreen.ad.entity.AdImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AdImageRepository extends JpaRepository<AdImage, UUID> {
}
