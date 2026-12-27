package br.com.locci.adscreen.screen.repository;

import br.com.locci.adscreen.screen.entity.ScreenTerm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScreenTermRepository extends JpaRepository<ScreenTerm, UUID> {

    /** Os que duram mais vêm primeiro. */
    List<ScreenTerm> findByOrganizationIdOrderByPaidUntilDesc(UUID organizationId);

    Optional<ScreenTerm> findByScreenId(UUID screenId);

    List<ScreenTerm> findByOrganizationIdAndScreenIdIn(UUID organizationId, Collection<UUID> screenIds);

    @Query("select distinct t.organizationId from ScreenTerm t")
    List<UUID> findOrganizationIds();

    long countByOrganizationId(UUID organizationId);

    /** Os tempos pagos que nenhuma TV está usando, na ordem em que as próximas TVs os recebem. */
    default List<ScreenTerm> findFree(UUID organizationId) {
        return findByOrganizationIdOrderByPaidUntilDesc(organizationId).stream().filter(t -> t.getScreenId() == null).toList();
    }
}
