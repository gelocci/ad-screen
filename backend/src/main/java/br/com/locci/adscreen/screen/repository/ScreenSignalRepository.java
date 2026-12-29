package br.com.locci.adscreen.screen.repository;

import br.com.locci.adscreen.screen.entity.ScreenSignal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/** Quem grava é o SignalService. */
public interface ScreenSignalRepository extends JpaRepository<ScreenSignal, UUID> {
}
