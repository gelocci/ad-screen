package br.com.locci.adscreen.organization.repository;

import br.com.locci.adscreen.organization.entity.OrganizationLogo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrganizationLogoRepository extends JpaRepository<OrganizationLogo, UUID> {
}
