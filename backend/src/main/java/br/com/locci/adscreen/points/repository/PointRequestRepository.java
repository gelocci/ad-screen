package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PointRequestRepository extends JpaRepository<PointRequest, UUID> {

    List<PointRequest> findTop20ByOrderByCreatedAtDesc();
}
