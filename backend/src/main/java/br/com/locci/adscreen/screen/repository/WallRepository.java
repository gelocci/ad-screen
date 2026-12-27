package br.com.locci.adscreen.screen.repository;

import br.com.locci.adscreen.screen.entity.Wall;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WallRepository extends JpaRepository<Wall, UUID> {

    List<Wall> findByOrganization_IdOrderByName(UUID organizationId);
}
