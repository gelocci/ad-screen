package br.com.locci.adscreen.feeds;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/** A agenda do Google e do Outlook, em iCal. Hoje é quarta, 30 de dezembro de 2026. */
class AgendaPorLinkTest {

    private static final Instant AGORA = Instant.parse("2026-12-30T13:00:00Z");

    private static final String FUSO = """
            BEGIN:VTIMEZONE
            TZID:E. South America Standard Time
            BEGIN:STANDARD
            DTSTART:16010101T000000
            TZOFFSETFROM:-0300
            TZOFFSETTO:-0300
            END:STANDARD
            END:VTIMEZONE
            """;

    @Test
    void osDeHojeEDeAmanha() throws Exception {
        assertEquals(List.of("2026-12-30 10:00-11:30 Reunião, equipe @Sala 2"), le(evento("DTSTART:20261230T130000Z\nDTEND:20261230T143000Z\nSUMMARY:Reunião\\, equipe\nLOCATION:Sala 2")));
        assertEquals(List.of("2026-12-31 09:00-null Visita @null"), le(evento("DTSTART;TZID=America/Sao_Paulo:20261231T090000\nSUMMARY:Visita")));
        assertEquals(List.of("2026-12-30 09:00-10:00 Outlook @null"),
                le(FUSO + evento("DTSTART;TZID=E. South America Standard Time:20261230T090000\nDTEND;TZID=E. South America Standard Time:20261230T100000\nSUMMARY:Outlook")));
        assertEquals(List.of("2026-12-30 null-null Feriado @null"), le(evento("DTSTART;VALUE=DATE:20261230\nDTEND;VALUE=DATE:20261231\nSUMMARY:Feriado")));
        for (String fora : new String[]{"DTSTART:20261229T130000Z\nDTEND:20261229T143000Z\nSUMMARY:Ontem", "DTSTART:20270101T130000Z\nSUMMARY:Depois",
                "DTSTART:20261230T130000Z\nSUMMARY:Segredo\nCLASS:PRIVATE", "DTSTART:20261230T130000Z\nSUMMARY:Cancelado\nSTATUS:CANCELLED", "DTSTART:20261230T130000Z"}) {
            assertEquals(List.of(), le(evento(fora)), fora);
        }
    }

    @Test
    void osQueSeRepetem() throws Exception {
        String semanal = "UID:a\nDTSTART;TZID=America/Sao_Paulo:20200106T083000\nDTEND;TZID=America/Sao_Paulo:20200106T093000\nSUMMARY:Diária\n";
        assertEquals(List.of("2026-12-30 08:30-09:30 Diária @null", "2026-12-31 08:30-09:30 Diária @null"), le(evento(semanal + "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR")));
        assertEquals(List.of("2026-12-31 08:30-09:30 Diária @null"),
                le(evento(semanal + "RRULE:FREQ=WEEKLY;BYDAY=MO,WE,TH\nEXDATE;TZID=America/Sao_Paulo:20261230T083000")));
        assertEquals(List.of(), le(evento(semanal + "RRULE:FREQ=DAILY;UNTIL=20261201T000000Z")));
        // só a de hoje mudou para as 15h
        assertEquals(List.of("2026-12-30 15:00-16:00 Mudou @null", "2026-12-31 08:30-09:30 Diária @null"), le(evento(semanal + "RRULE:FREQ=DAILY")
                + evento("UID:a\nRECURRENCE-ID;TZID=America/Sao_Paulo:20261230T083000\nDTSTART;TZID=America/Sao_Paulo:20261230T150000\nDTEND;TZID=America/Sao_Paulo:20261230T160000\nSUMMARY:Mudou")));
        assertEquals(List.of("2026-12-30 null-null Aniversário @null"), le(evento("DTSTART;VALUE=DATE:19901230\nSUMMARY:Aniversário\nRRULE:FREQ=YEARLY")));
    }

    @Test
    void osQuePassamDaMeiaNoite() throws Exception {
        assertEquals(List.of("2026-12-29 22:00-02:00 Festa @null"), le(evento("DTSTART:20261230T010000Z\nDTEND:20261230T050000Z\nSUMMARY:Festa")));
        assertEquals(List.of("2026-12-30 null-null Feira @null", "2026-12-31 00:00-18:00 Feira @null"),
                le(evento("DTSTART:20261228T120000Z\nDTEND:20261231T210000Z\nSUMMARY:Feira")));
        assertEquals(List.of("2026-12-30 null-null Férias @null", "2026-12-31 null-null Férias @null"),
                le(evento("DTSTART;VALUE=DATE:20261220\nDTEND;VALUE=DATE:20270110\nSUMMARY:Férias")));
    }

    @Test
    void oFusoEOLink() throws Exception {
        assertEquals(List.of("2026-12-30 09:00-null Manaus @null"), le("X-WR-TIMEZONE:America/Manaus\n" + evento("DTSTART:20261230T130000Z\nSUMMARY:Manaus")));
        assertEquals(List.of("2026-12-30 10:00-null Pública @null"), le("X-WR-TIMEZONE:UTC\n" + evento("DTSTART:20261230T130000Z\nSUMMARY:Pública")));
        assertEquals("https://calendar.google.com/calendar/ical/loja%40group.calendar.google.com/public/basic.ics",
                CalendarFile.download("https://calendar.google.com/calendar/embed?src=loja%40group.calendar.google.com&ctz=America%2FSao_Paulo"));
        assertTrue(CalendarFile.isCalendar("https://outlook.office365.com/owa/calendar/a/b/calendar.ics"));
        assertFalse(CalendarFile.isCalendar("https://api.example.com/agenda"));
        assertThrows(IOException.class, () -> new CalendarFile("<html>").fields(800, UnaryOperator.identity(), AGORA));
    }

    private static String evento(String linhas) {
        return "BEGIN:VEVENT\n" + linhas + "\nEND:VEVENT\n";
    }

    private static List<String> le(String conteudo) throws IOException {
        String texto = ("BEGIN:VCALENDAR\nVERSION:2.0\nPRODID:teste\n" + conteudo + "END:VCALENDAR\n").replace("\n", "\r\n");
        Map<String, String> campos = new CalendarFile(texto).fields(800, UnaryOperator.identity(), AGORA);
        List<String> todos = new ArrayList<>();
        for (int i = 0; i < Integer.parseInt(campos.get("total")); i++) {
            todos.add(campos.get(i + ".dias") + " " + campos.get(i + ".inicio") + "-" + campos.get(i + ".fim") + " " + campos.get(i + ".nome") + " @" + campos.get(i + ".lugar"));
        }
        return todos;
    }
}
