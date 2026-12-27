package br.com.locci.adscreen.onboarding.dto;

import jakarta.validation.constraints.*;

/** Cadastro da empresa por quem já entrou com a conta gelocci. */
public record CompanyRequest(

        @NotBlank(message = "Escreva o nome da empresa.")
        String organizationName,

        /** O nome antes do domínio. Vazio quando ainda não há um endereço por organização: aí sai do nome. */
        String address
) {
}
