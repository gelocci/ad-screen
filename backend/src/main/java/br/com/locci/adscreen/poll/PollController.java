package br.com.locci.adscreen.poll;

import br.com.locci.adscreen.common.ShortId;
import br.com.locci.adscreen.poll.PollService.Ballot;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.function.Supplier;

/** A página de votar, que o QR code da TV abre. */
@Controller
@RequestMapping("/vote/{code}")
public class PollController {

    private static final String VOTER = "voter";

    private final PollService polls;

    public PollController(PollService polls) {
        this.polls = polls;
    }

    @GetMapping
    public String page(@PathVariable String code, Model model) {
        model.addAttribute("unsaved", ShortId.isUnsaved(code));
        try {
            model.addAttribute("question", polls.ballot(code, null).question());
        } catch (NoSuchElementException e) {
            model.addAttribute("question", null);
        }
        return "poll/vote";
    }

    @GetMapping("/ballot")
    @ResponseBody
    public ResponseEntity<?> ballot(@PathVariable String code, @CookieValue(name = VOTER, required = false) String voter) {
        return answer(ResponseEntity.ok(), () -> polls.ballot(code, known(voter)));
    }

    @PostMapping
    @ResponseBody
    public ResponseEntity<?> vote(@PathVariable String code, @RequestParam String answer,
                                  @CookieValue(name = VOTER, required = false) String voter, HttpServletRequest request) {
        UUID id = known(voter) == null ? UUID.randomUUID() : known(voter);
        ResponseCookie cookie = ResponseCookie.from(VOTER, id.toString()).path("/vote").maxAge(Duration.ofDays(365))
                .httpOnly(true).secure(request.isSecure()).sameSite("Lax").build();
        return answer(ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()), () -> polls.vote(code, id, answer));
    }

    private static UUID known(String voter) {
        try {
            return voter == null ? null : UUID.fromString(voter);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<?> answer(ResponseEntity.BodyBuilder ok, Supplier<Ballot> work) {
        try {
            return ok.cacheControl(CacheControl.noStore()).body(work.get());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.GONE).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
