package br.com.locci.adscreen.poll;

import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class PollAdminController {

    private final PollService polls;
    private final AdService adService;
    private final AdminContextService context;

    public PollAdminController(PollService polls, AdService adService, AdminContextService context) {
        this.polls = polls;
        this.adService = adService;
        this.context = context;
    }

    /** Zera a enquete do anúncio. Todos podem votar de novo. */
    @PostMapping({"/admin/ads/{id}/votes/clear", "/platform/ads/{id}/votes/clear"})
    public ResponseEntity<Void> clear(@PathVariable UUID id, Authentication auth) {
        context.requireEditor(auth, adService.findAd(id).getOrganization().getId());
        polls.clear(id);
        return ResponseEntity.noContent().build();
    }
}
