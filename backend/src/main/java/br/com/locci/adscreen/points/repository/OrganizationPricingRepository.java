package br.com.locci.adscreen.points.repository;

import br.com.locci.adscreen.points.entity.OrganizationPricing;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrganizationPricingRepository extends JpaRepository<OrganizationPricing, UUID> {
}
