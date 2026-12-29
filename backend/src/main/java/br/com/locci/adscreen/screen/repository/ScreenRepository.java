package br.com.locci.adscreen.screen.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ScreenRepository extends JpaRepository<Screen, UUID> {

    List<Screen> findByOrganization_Id(UUID organizationId);

    List<Screen> findByOrganization_IdAndStatus(UUID organizationId, ScreenStatus status);

    List<Screen> findByOrganizationIsNullOrderByCreatedAtDesc();

    List<Screen> findByWall_IdOrderByWallPosition(UUID wallId);

    @Query("""
        select s from Screen s join fetch s.organization o
        where s.status = br.com.locci.adscreen.screen.entity.ScreenStatus.ACTIVE
          and o.id = :organizationId
        order by s.name
    """)
    List<Screen> findAvailableFor(UUID organizationId);

    @Query("""
        select s from Screen s join fetch s.organization o
        where s.status = br.com.locci.adscreen.screen.entity.ScreenStatus.ACTIVE
        order by o.name, s.name
    """)
    List<Screen> findAllActive();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AdPlacement p where p.screen.id = :screenId")
    void deletePlacements(UUID screenId);

    @Query("select s.number from Screen s where s.organization.id = :organizationId")
    List<Integer> findNumbers(UUID organizationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AdPlacement p set p.screen = :to where p.screen = :from")
    void movePlacements(Screen from, Screen to);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "update wall set lead_screen_id = :to where lead_screen_id = :from")
    void moveWallLead(UUID from, UUID to);

    /** O próximo dono não vê desde quando ela estava sem sinal. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ScreenSignal s where s.screenId = :screenId")
    void deleteSignal(UUID screenId);

    /** O histórico é de quem usava a TV. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
        with outages as (delete from screen_outage where screen_id = :screenId),
             plays as (delete from screen_play where screen_id = :screenId)
        update screen set monitored_since = null where id = :screenId
    """)
    void deleteHistory(UUID screenId);

    /** O histórico continua no aparelho novo. O silêncio do antigo até a troca é uma queda. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
        with outages as (update screen_outage set screen_id = :to where screen_id = :from),
             plays as (update screen_play set screen_id = :to where screen_id = :from),
             last as (insert into screen_outage (screen_id, started_at, ended_at, reason, opens_at, closes_at)
                 select :to, g.seen_at, now(), 'REPLACED', s.opens_at, s.closes_at from screen_signal g join screen s on s.id = :to
                 where g.screen_id = :from and g.seen_at < now() - interval '2 minutes'),
             old as (update screen set monitored_since = null where id = :from)
        update screen set monitored_since = (select monitored_since from screen where id = :from) where id = :to
    """)
    void moveHistory(UUID from, UUID to);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Screen s where s.id = :screenId")
    void deleteWithEverything(UUID screenId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Screen s where s.organization.id = :organizationId")
    void deleteAllOf(UUID organizationId);

    /** TVs sem dono que não estão com o QR code na tela: a página aberta renova o código a cada 10 minutos. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        delete from Screen s
        where s.organization is null and s.createdAt < :before
          and not exists (select a.id from ActivationSession a where a.screen = s and a.expiresAt > :before)
    """)
    int deleteAbandoned(Instant before);

    long countBy();

    long countByStatus(ScreenStatus status);

    long countByOrganization_Id(UUID organizationId);

    long countByOrganization_IdAndStatus(UUID organizationId, ScreenStatus status);
}
