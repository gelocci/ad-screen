package br.com.locci.adscreen.organization.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.List;
import br.com.locci.adscreen.organization.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    Optional<Organization> findBySlug(String slug);

    boolean existsBySlug(String slug);

    long countBy();

    List<Organization> findAllByOrderByName();

    /** Leva junto anúncios, contratações e vínculos (ON DELETE CASCADE). As TVs saem antes, por ScreenRepository. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Organization o where o.id = :id")
    void deleteWithEverything(UUID id);

    /** Segura a linha até o fim da transação, para duas ativações ao mesmo tempo não passarem do limite. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organization o where o.id = :id")
    Optional<Organization> findForUpdate(UUID id);
}
