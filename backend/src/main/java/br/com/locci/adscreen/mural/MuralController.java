package br.com.locci.adscreen.mural;

import br.com.locci.adscreen.common.ShortId;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.NoSuchElementException;

/** A página de mandar fotos e recados, que o QR code da TV abre. */
@Controller
@RequestMapping("/send/{code}")
public class MuralController {

    private final MuralService mural;

    public MuralController(MuralService mural) {
        this.mural = mural;
    }

    @GetMapping
    public String page(@PathVariable String code, Model model) {
        model.addAttribute("unsaved", ShortId.isUnsaved(code));
        try {
            model.addAttribute("invite", mural.invite(code));
        } catch (NoSuchElementException e) {
            model.addAttribute("invite", null);
        }
        return "mural/send";
    }

    @PostMapping
    @ResponseBody
    public ResponseEntity<String> send(@PathVariable String code, @RequestParam(required = false) MultipartFile photo,
                                       @RequestParam(required = false) String text, @RequestParam(required = false) String name) throws IOException {
        try {
            mural.send(code, photo == null ? null : photo.getBytes(), text, name);
            return ResponseEntity.noContent().build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.GONE).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
