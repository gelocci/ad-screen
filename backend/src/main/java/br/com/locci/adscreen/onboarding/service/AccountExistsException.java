package br.com.locci.adscreen.onboarding.service;

/** O e-mail já tem conta e a senha não é a dela. */
public class AccountExistsException extends IllegalArgumentException {

    public AccountExistsException() {
        super("Este e-mail já tem conta. Digite a senha dela para criar a organização na mesma conta.");
    }
}
