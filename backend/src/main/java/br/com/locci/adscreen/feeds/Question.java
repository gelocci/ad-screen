package br.com.locci.adscreen.feeds;

import java.util.List;

/** Uma pergunta do quiz. A primeira resposta é a certa: quem mistura é o ad.js. */
public record Question(String group, String text, List<String> answers) {
}
