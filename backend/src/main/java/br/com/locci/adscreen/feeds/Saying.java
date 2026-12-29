package br.com.locci.adscreen.feeds;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Uma frase, uma curiosidade ou um fato da história. group é o assunto, como em sayings/phrases.json, who é de quem é a
 * frase e year, o ano do fato. Os que não se aplicam ficam nulos.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Saying(String group, String text, String who, Integer year) {
}
