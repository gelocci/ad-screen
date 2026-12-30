package br.com.locci.adscreen.feeds;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Uma planilha em CSV. A primeira linha tem o nome das colunas: a segunda linha vira 0.nome, 0.preco, 0.secao e 0.descricao, ou, na agenda, 0.inicio, 0.fim, 0.nome, 0.lugar e 0.dias. */
record Sheet(String csv) {

    private static final Pattern GOOGLE = Pattern.compile("https?://docs\\.google\\.com/spreadsheets/d/(e/)?([\\w-]+).*");
    private static final Pattern TAB = Pattern.compile("[?&#]gid=(\\d+)");
    private static final Map<String, String> COLUMNS = Map.of(
            "nome", "produto|nome|item|prato|servico|compromisso|evento|titulo|atividade|aula|name|product",
            "preco", "preco|valor|price",
            "secao", "secao|categoria|grupo|tipo|section|category",
            "descricao", "descricao|detalhes?|observacao|description",
            "inicio", "inicio|comeca|comeco|hora|horario|start",
            "fim", "fim|termina|termino|end",
            "lugar", "lugar|local|sala|onde|place",
            "dias", "dia|data|quando|day|date");

    static boolean isGoogle(String address) {
        return GOOGLE.matcher(address).matches();
    }

    /** O link que a pessoa copia do Google abre o editor. Este baixa a mesma aba. Os outros endereços ficam como estão. */
    static String download(String address) {
        Matcher google = GOOGLE.matcher(address);
        if (!google.matches()) {
            return address;
        }
        Matcher tab = TAB.matcher(address);
        String gid = tab.find() ? "&gid=" + tab.group(1) : "";
        return "https://docs.google.com/spreadsheets/d/" + (google.group(1) == null
                ? google.group(2) + "/export?format=csv" : "e/" + google.group(2) + "/pub?output=csv") + gid;
    }

    Map<String, String> fields(int most, UnaryOperator<String> clean) throws IOException {
        List<List<String>> rows = rows();
        List<String> names = rows.isEmpty() ? List.of() : rows.getFirst().stream().map(Sheet::column).toList();
        if (!names.contains("nome") || !names.contains("preco") && !names.contains("inicio")) {
            throw new IOException("planilha sem as colunas de nome e de preço ou início");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        int number = 0;
        for (List<String> row : rows.subList(1, rows.size())) {
            Map<String, String> line = new LinkedHashMap<>();
            for (int i = 0; i < Math.min(row.size(), names.size()); i++) {
                String value = clean.apply(row.get(i));
                if (names.get(i) != null && !value.isEmpty()) {
                    line.putIfAbsent(names.get(i), value);
                }
            }
            if (!line.containsKey("nome")) {
                continue;
            }
            if (fields.size() + line.size() > most) {
                break;
            }
            for (Map.Entry<String, String> cell : line.entrySet()) {
                fields.put(number + "." + cell.getKey(), cell.getValue());
            }
            number++;
        }
        return fields;
    }

    private static String column(String title) {
        String plain = Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("[^A-Za-z ]", "").strip().toLowerCase();
        return COLUMNS.entrySet().stream().filter(c -> plain.matches("(" + c.getValue() + ")s?( .*)?")).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** Com vírgula ou ponto e vírgula, e aspas em volta do que tem um dos dois dentro. */
    private List<List<String>> rows() {
        String text = csv.startsWith("\uFEFF") ? csv.substring(1) : csv;
        String first = text.lines().findFirst().orElse("");
        char split = first.contains(";") && !first.contains(",") ? ';' : ',';
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    cell.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append(c);
                    i++;
                } else {
                    quoted = false;
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == split || c == '\n') {
                row.add(cell.toString());
                cell.setLength(0);
                if (c == '\n') {
                    rows.add(row);
                    row = new ArrayList<>();
                }
            } else if (c != '\r') {
                cell.append(c);
            }
        }
        row.add(cell.toString());
        rows.add(row);
        return rows;
    }
}
