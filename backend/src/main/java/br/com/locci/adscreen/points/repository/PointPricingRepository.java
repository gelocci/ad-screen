package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.PointPricing;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointPricingRepository extends JpaRepository<PointPricing, Integer> {
}
