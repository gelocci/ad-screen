package br.com.locci.adscreen.onboarding.dto;

import jakarta.validation.constraints.*;

public record RegisterRequest(

        @NotBlank(message = "Escreva o nome da empresa.")
        String organizationName,

        @NotBlank(message = "Escreva o seu nome.")
        @Size(max = 255, message = "O nome é longo demais.")
        String name,

        @NotBlank(message = "Escreva o seu e-mail.")
        @Email(message = "Confira o e-mail.")
        String email,

        @NotBlank(message = "Crie uma senha.")
        @Size(min = 8, max = 72, message = "A senha precisa ter de 8 a 72 caracteres.")
        String password,

        /** Zero para quem só quer anunciar nas TVs dos outros. */
        @Min(value = 0, message = "Escolha de 0 a 100 pontos.")
        @Max(value = 100, message = "Escolha de 0 a 100 pontos.")
        int points
) {
}
