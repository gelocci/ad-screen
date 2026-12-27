package br.com.locci.adscreen.login;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;

/** As telas mostram senha ou não conforme o login em uso. */
@ControllerAdvice(annotations = Controller.class)
public class LoginAdvice {

    private final CentralLogin centralLogin;

    public LoginAdvice(CentralLogin centralLogin) {
        this.centralLogin = centralLogin;
    }

    @ModelAttribute("centralLogin")
    public boolean centralLogin() {
        return centralLogin.enabled();
    }

    /** Quem tem conta mas ainda não cadastrou a empresa vai para o cadastro. */
    @ExceptionHandler(NoCompanyException.class)
    public String noCompany() {
        return "redirect:/register";
    }
}
