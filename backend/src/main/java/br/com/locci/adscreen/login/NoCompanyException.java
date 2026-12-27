package br.com.locci.adscreen.login;

public class NoCompanyException extends RuntimeException {

    public NoCompanyException() {
        super("A pessoa ainda não está em nenhuma empresa.");
    }
}
