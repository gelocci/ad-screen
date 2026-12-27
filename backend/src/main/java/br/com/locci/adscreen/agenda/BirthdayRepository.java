package br.com.locci.adscreen.agenda;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface BirthdayRepository extends JpaRepository<Birthday, UUID> {

    List<Birthday> findByOrganizationIdOrderByMonthAscDayAscNameAsc(UUID organizationId);
}
