package br.com.locci.adscreen.tickets;

import br.com.locci.adscreen.tickets.TicketService.Counter;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.NoSuchElementException;
import java.util.function.Supplier;

/** A tela de chamar senhas, no celular de quem atende. Quem tem o link entra, sem login. */
@Controller
@RequestMapping("/tickets/{secret}")
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping
    public String page(@PathVariable String secret, Model model) {
        try {
            model.addAttribute("title", tickets.counter(secret).title());
        } catch (NoSuchElementException e) {
            model.addAttribute("title", null);
        }
        return "tickets/call";
    }

    @GetMapping("/counter")
    @ResponseBody
    public ResponseEntity<?> counter(@PathVariable String secret) {
        return answer(() -> tickets.counter(secret));
    }

    @PostMapping("/next")
    @ResponseBody
    public ResponseEntity<?> next(@PathVariable String secret, @RequestParam int desk, @RequestParam(defaultValue = "false") boolean priority) {
        return answer(() -> tickets.next(secret, desk, priority));
    }

    @PostMapping("/again")
    @ResponseBody
    public ResponseEntity<?> again(@PathVariable String secret, @RequestParam int desk) {
        return answer(() -> tickets.again(secret, desk));
    }

    @PostMapping("/number")
    @ResponseBody
    public ResponseEntity<?> number(@PathVariable String secret, @RequestParam int desk, @RequestParam String number) {
        return answer(() -> tickets.call(secret, desk, number));
    }

    @PostMapping("/restart")
    @ResponseBody
    public ResponseEntity<?> restart(@PathVariable String secret, @RequestParam int regular, @RequestParam(defaultValue = "1") int priority) {
        return answer(() -> tickets.restart(secret, regular, priority));
    }

    private static ResponseEntity<?> answer(Supplier<Counter> work) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(work.get());
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.GONE).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
