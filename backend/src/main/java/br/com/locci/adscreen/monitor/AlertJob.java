package br.com.locci.adscreen.monitor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Procura as TVs que saíram do ar. O problema de uma organização não impede as outras. */
@Component
public class AlertJob {

    private static final Logger log = LoggerFactory.getLogger(AlertJob.class);

    private final AlertService alerts;

    public AlertJob(AlertService alerts) {
        this.alerts = alerts;
    }

    @Scheduled(cron = "${app.alerts.cron}")
    public void run() {
        for (UUID organizationId : alerts.watched()) {
            try {
                alerts.warn(organizationId);
            } catch (RuntimeException e) {
                log.error("O aviso de TV fora do ar da organização {} falhou", organizationId, e);
            }
        }
    }
}
