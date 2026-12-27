package br.com.locci.adscreen.screen.repository;

import br.com.locci.adscreen.screen.entity.ScreenSignal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

public interface ScreenSignalRepository extends JpaRepository<ScreenSignal, UUID> {

    /** Só vale para TV ativada. Devolve zero quando ela não existe ou não tem dono. */
    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
        insert into screen_signal (screen_id, seen_at, ad_id)
        select s.id, now(), cast(:adId as uuid) from screen s where s.id = :screenId and s.organization_id is not null
        on conflict (screen_id) do update set seen_at = excluded.seen_at, ad_id = excluded.ad_id
    """)
    int record(UUID screenId, String adId);
}
