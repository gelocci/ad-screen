package br.com.locci.adscreen.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    /** A página de apresentação. O arquivo é frontend/landing/index.html, copiado para cá no build. */
    @GetMapping("/")
    public String home() {
        return "forward:/landing/index.html";
    }

    /** Anúncios de exemplo por tipo de negócio, com link na landing. */
    @GetMapping("/examples")
    public String examples() {
        return "examples";
    }
}
