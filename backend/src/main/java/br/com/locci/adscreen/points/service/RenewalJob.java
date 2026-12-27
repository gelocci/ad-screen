package br.com.locci.adscreen.points.service;

import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.UUID;
import java.util.function.Consumer;

/** Passa por todas as organizações. O problema de uma não impede as outras. */
@Component
public class RenewalJob {

    private static final Logger log = LoggerFactory.getLogger(RenewalJob.class);

    private final ScreenTermRepository termRepository;
    private final RenewalService renewalService;

    public RenewalJob(ScreenTermRepository termRepository, RenewalService renewalService) {
        this.termRepository = termRepository;
        this.renewalService = renewalService;
    }

    @Scheduled(cron = "${app.renewals.cron}", zone = "America/Sao_Paulo")
    public void run() {
        int hour = LocalTime.now(ScreenTerm.BRASILIA).getHour();
        for (UUID organizationId : termRepository.findOrganizationIds()) {
            attempt(organizationId, renewalService::renew);
            attempt(organizationId, renewalService::dropEmpty);
            if (hour >= 9 && hour < 20) { // ninguém recebe e-mail de madrugada
                attempt(organizationId, renewalService::warn);
            }
        }
    }

    private static void attempt(UUID organizationId, Consumer<UUID> step) {
        try {
            step.accept(organizationId);
        } catch (RuntimeException e) {
            log.error("A renovação da organização {} falhou", organizationId, e);
        }
    }
}
