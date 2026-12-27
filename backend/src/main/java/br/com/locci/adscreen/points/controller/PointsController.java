package br.com.locci.adscreen.points.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Os pontos agora ficam nas TVs. Quem guardou o endereço antigo chega lá. */
@Controller
public class PointsController {

    @GetMapping("/admin/points")
    public String page() {
        return "redirect:/admin/screens";
    }
}
