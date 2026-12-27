package br.com.locci.adscreen.agenda;

import java.util.List;

/**
 * Os aniversariantes da semana, como o ad.js desenha.
 * until é quando deixa de valer, na hora do local em milissegundos, para ler como UTC, igual ao relógio de /tv/info.
 */
public record Agenda(long until, List<Person> week) {

    /** firstName vai em "Parabéns, Ana!". */
    public record Person(String weekday, int day, boolean today, String name, String firstName, String initials,
                         String note) {
    }
}
