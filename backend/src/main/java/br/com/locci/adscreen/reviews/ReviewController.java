package br.com.locci.adscreen.reviews;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.reviews.ReviewService.Unavailable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** A busca da loja no Google, no editor. Cada consulta é paga: só para quem contratou. */
@RestController
@RequestMapping({"/admin/places", "/platform/places"})
public class ReviewController {

    private interface Answer {
        Object get() throws Unavailable;
    }

    private final ReviewService reviews;
    private final AdminContextService context;

    public ReviewController(ReviewService reviews, AdminContextService context) {
        this.reviews = reviews;
        this.context = context;
    }

    @GetMapping
    public ResponseEntity<?> search(@RequestParam String q, Authentication auth) {
        String text = q.strip();
        return text.isEmpty() || text.length() > 100 ? ResponseEntity.badRequest().build() : answer(auth, () -> reviews.search(text));
    }

    @GetMapping("/{id:[\\w-]{5,300}}")
    public ResponseEntity<?> place(@PathVariable String id, Authentication auth) {
        return answer(auth, () -> reviews.read(id));
    }

    private ResponseEntity<?> answer(Authentication auth, Answer work) {
        if (!context.isSuperAdmin(auth) && context.getUserOrganizations(auth).stream()
                .noneMatch(o -> o.isGoogleReviews() && context.canEdit(auth, o.getId()))) {
            throw new AccessDeniedException("As avaliações do Google são um serviço à parte.");
        }
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(work.get());
        } catch (Unavailable e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(e.getMessage());
        }
    }
}
