package br.com.locci.adscreen.onboarding.dto;

import jakarta.validation.constraints.*;

/** Cadastro da empresa por quem já entrou com a conta gelocci. */
public record CompanyRequest(

        @NotBlank(message = "Escreva o nome da empresa.")
        String organizationName,

        /** Zero para quem só quer anunciar nas TVs dos outros. */
        @Min(value = 0, message = "Escolha de 0 a 100 pontos.")
        @Max(value = 100, message = "Escolha de 0 a 100 pontos.")
        int points
) {
}
