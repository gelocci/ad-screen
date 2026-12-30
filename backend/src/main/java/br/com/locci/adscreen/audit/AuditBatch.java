package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdItem;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.entity.PlacementStatus;
import br.com.locci.adscreen.agenda.Birthday;
import br.com.locci.adscreen.common.Moments;
import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.*;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.team.OrganizationInvite;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.Permission;
import org.springframework.jdbc.core.JdbcOperations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** As mudanças de uma transação, contadas do jeito que se fala: uma frase por coisa que a pessoa fez. */
class AuditBatch {

    /** Os campos que interessam, com o nome da tela. O que não está aqui é detalhe interno. Sem valores: "Foto trocada". */
    private static final Map<String, String> AD = fields("title", "Título", "subtitle", "Texto", "badge", "Selo", "format", "Formato",
            "color", "Cor", "customColor", "Cor escolhida", "figure", "Figura", "priceCents", "Preço", "oldPriceCents", "Preço antigo",
            "endsAt", "Acaba em", "link", "Link", "eventDate", "Data", "transition", "Transição", "itemSeconds", "Segundos por produto",
            "standing", "Em pé", "topics", "!Assuntos trocados", "imageVersion", "!Foto trocada", "videoVersion", "!Vídeo trocado",
            "motion", "!Animação mudada", "neon", "!Desenho do letreiro trocado", "art", "!Desenho mudado");
    private static final Map<String, String> ITEM = fields("name", "nome", "priceCents", "preço", "detail", "unidade", "code", "código",
            "imageVersion", "!foto trocada");
    private static final Map<String, String> SCREEN = fields("name", "Nome", "place", "Onde fica", "city", "Cidade", "address", "Endereço", "opensAt", "Começa às",
            "closesAt", "Para às", "mount", "Posição", "layout", "Tela", "columnText", "Texto da coluna", "columnLink", "Link da coluna",
            "columnLogo", "Logo na coluna", "columnForecast", "Previsão na coluna", "footer", "Rodapé", "ticker", "Frases do rodapé",
            "stripShows", "!O que passa na faixa mudou", "stripText", "Texto da faixa",
            "stripApi", "!API da faixa mudada", "stripEvery", "!Tempo da API da faixa mudado", "stripStill", "Faixa parada",
            "storeHours", "Horário no rodapé", "storeContact", "Contato no rodapé", "transition", "Transição",
            "varyTransition", "Variar a transição", "acceptsThirdParty", "Aceita anúncios de fora");
    private static final Map<String, String> WALL = fields("name", "Nome", "shape", "Forma", "gap", "Espaço entre as TVs",
            "turnedLeft", "Virado para a esquerda", "infoText", "Texto", "infoLink", "Link");
    private static final Map<String, String> PRICE = fields("monthlyCents", "Por TV, por mês", "discountEvery", "TVs para ter desconto",
            "discountPercent", "Desconto por TVs (%)");

    /** Uma frase, que vai ganhando detalhes. whole: a coisa foi criada ou excluída, e os campos dela não importam. */
    private static class Note {
        final AuditKind kind;
        final UUID organizationId;
        final UUID subject;
        final Set<String> details = new LinkedHashSet<>();
        String text;
        boolean whole;

        Note(AuditKind kind, UUID organizationId, UUID subject, String text) {
            this.kind = kind;
            this.organizationId = organizationId;
            this.subject = subject;
            this.text = text;
        }
    }

    private record Slot(UUID adId, UUID screenId, UUID organizationId, String screen) {
    }

    private final Map<Object, Note> notes = new LinkedHashMap<>();
    private final Map<UUID, String> titles = new HashMap<>();
    private final List<Slot> placed = new ArrayList<>();
    private final List<Slot> removed = new ArrayList<>();
    private final Set<UUID> created = new HashSet<>();
    private final List<String> birthdays = new ArrayList<>();
    private UUID birthdaysOf;
    private String newcomer; // a conta que acabou de nascer ou de ganhar senha: é ela que está fazendo tudo isto
    private boolean bought;
    private boolean joined;

    static boolean cares(Object entity) {
        return entity instanceof Ad || entity instanceof AdItem || entity instanceof AdPlacement || entity instanceof Screen
                || entity instanceof Wall || entity instanceof ScreenTerm || entity instanceof PointRequest || entity instanceof PointPricing
                || entity instanceof OrganizationPricing || entity instanceof PaymentCard || entity instanceof Birthday
                || entity instanceof OrganizationInvite || entity instanceof OrganizationUser || entity instanceof Organization
                || entity instanceof AppUser || entity instanceof ContactMessage;
    }

    void add(Change c) {
        switch (c.entity()) {
            case Ad ad -> ad(c, ad);
            case AdItem item -> item(c, item);
            case AdPlacement placement -> placement(c, placement);
            case Screen screen -> screen(c, screen);
            case Wall wall -> wall(c, wall);
            case ScreenTerm term -> term(c, term);
            case PointRequest request -> request(c, request);
            case PointPricing p -> pricing(c, null, "Mudou o preço padrão");
            case OrganizationPricing p -> pricing(c, p.getOrganizationId(), "Mudou o preço da organização");
            case PaymentCard card -> card(c, card);
            case Birthday birthday -> birthday(c, birthday);
            case OrganizationInvite invite -> invite(c, invite);
            case OrganizationUser member -> member(c, member);
            case Organization organization -> organization(c, organization);
            case AppUser user -> user(c, user);
            case ContactMessage message -> message(c, message);
            default -> { }
        }
    }

    private Note note(Object key, AuditKind kind, UUID organizationId, UUID subject, String text) {
        return notes.computeIfAbsent(key, k -> new Note(kind, organizationId, subject, text));
    }

    /** Cria ou completa a frase, se algum campo que interessa mudou. */
    private void changed(Object key, AuditKind kind, UUID organizationId, UUID subject, String text, List<String> details) {
        if (details.isEmpty()) return;
        Note note = note(key, kind, organizationId, subject, text);
        if (!note.whole) note.details.addAll(details);
    }

    private void whole(Object key, AuditKind kind, UUID organizationId, UUID subject, String text) {
        Note note = note(key, kind, organizationId, subject, text);
        note.text = text;
        note.whole = true;
        note.details.clear();
    }

    // ── Anúncios ──

    private void ad(Change c, Ad ad) {
        titles.put(ad.getId(), ad.getTitle());
        UUID owner = c.ref("organization");
        if (c.isInsert()) {
            created.add(ad.getId());
            whole(ad.getId(), AuditKind.AD, owner, ad.getId(), "Criou o anúncio " + ad.getTitle());
        } else if (c.isDelete()) {
            whole(ad.getId(), AuditKind.AD, owner, ad.getId(), "Excluiu o anúncio " + ad.getTitle());
        } else {
            changed(ad.getId(), AuditKind.AD, owner, ad.getId(), "Mudou o anúncio " + ad.getTitle(), describe(c, AD));
        }
    }

    private void item(Change c, AdItem item) {
        UUID adId = c.ref("ad");
        String name = (String) c.value("name");
        List<String> details = c.isInsert() ? List.of("Produto novo: " + name + ", " + Money.format((Integer) c.value("priceCents")))
                : c.isDelete() ? List.of("Produto retirado: " + name)
                : describe(c, ITEM).stream().map(d -> name + ", " + d).toList();
        if (details.isEmpty() || notes.containsKey(adId) && notes.get(adId).whole) return;
        changed(adId, AuditKind.AD, owner(c, adId), adId, "Mudou o anúncio " + title(c, adId), details);
    }

    private void placement(Change c, AdPlacement placement) {
        UUID adId = c.ref("ad");
        UUID screenId = c.ref("screen");
        Slot slot = new Slot(adId, screenId, owner(c, adId), c.read("screen", "name", screenId));
        if (!c.isDelete()) title(c, adId); // apagado, ele pode já não estar no banco: é lido no fim, junto com o anúncio
        else titles.computeIfAbsent(adId, id -> c.read("ad", "title", id));
        if (c.isInsert()) {
            placed.add(slot);
            return;
        }
        if (c.isDelete()) {
            removed.add(slot);
            return;
        }
        String title = titles.get(adId);
        if (c.touched("status") && placement.getStatus() != PlacementStatus.PENDING) {
            note(List.of("status", placement.getId()), AuditKind.AD, slot.organizationId(), adId,
                    (placement.getStatus() == PlacementStatus.APPROVED ? "Aprovou " : "Recusou ") + title + " na TV " + slot.screen());
        }
        if (c.touched("enabled")) {
            note(List.of("enabled", placement.getId()), AuditKind.AD, slot.organizationId(), adId,
                    (placement.isEnabled() ? "Voltou a passar " : "Parou de passar ") + title + " na TV " + slot.screen());
        }
        if (c.touched("durationSeconds")) {
            changed(List.of("seconds", placement.getId()), AuditKind.AD, slot.organizationId(), adId, "Mudou " + title + " na TV " + slot.screen(),
                    List.of("Tempo na tela: de " + c.before().get("durationSeconds") + " s para " + c.after().get("durationSeconds") + " s"));
        }
        if (c.touched("position")) {
            note(List.of("order", screenId), AuditKind.AD, slot.organizationId(), screenId, "Mudou a ordem dos anúncios na TV " + slot.screen());
        }
    }

    private String title(Change c, UUID adId) {
        return titles.computeIfAbsent(adId, id -> c.read("ad", "title", id));
    }

    private static UUID owner(Change c, UUID adId) {
        String owner = c.read("ad", "organization_id", adId);
        return owner == null ? null : UUID.fromString(owner);
    }

    private void birthday(Change c, Birthday birthday) {
        if (c.isInsert()) {
            birthdaysOf = birthday.getOrganizationId();
            birthdays.add(birthday.getName());
        } else if (c.isDelete()) {
            note(birthday.getId(), AuditKind.AD, birthday.getOrganizationId(), null, "Excluiu o aniversário de " + birthday.getName());
        }
    }

    // ── TVs ──

    private void screen(Change c, Screen screen) {
        UUID id = screen.getId();
        UUID now = c.ref("organization");
        UUID before = Change.idOf(c.before().get("organization"));
        String name = (String) c.value("name");
        if (c.isInsert()) {
            if (now != null) whole(id, AuditKind.SCREEN, now, id, "Cadastrou a TV " + name);
        } else if (c.isDelete()) {
            if (now != null) whole(id, AuditKind.SCREEN, now, id, "Excluiu a TV " + name);
        } else if (now != null && !now.equals(before)) {
            whole(id, AuditKind.SCREEN, now, id, "Ativou a TV " + name);
        } else if (now == null && before != null) {
            whole(id, AuditKind.SCREEN, before, id, "Desativou a TV " + c.before().get("name"));
        } else if (now != null) {
            changed(id, AuditKind.SCREEN, now, id, "Mudou a TV " + name, describe(c, SCREEN));
        }
    }

    private void wall(Change c, Wall wall) {
        UUID owner = c.ref("organization");
        if (c.isInsert()) whole(wall.getId(), AuditKind.SCREEN, owner, wall.getId(), "Criou o painel " + wall.getName());
        else if (c.isDelete()) whole(wall.getId(), AuditKind.SCREEN, owner, wall.getId(), "Desfez o painel " + wall.getName());
        else changed(wall.getId(), AuditKind.SCREEN, owner, wall.getId(), "Mudou o painel " + wall.getName(), describe(c, WALL));
    }

    // ── Preços e pagamentos ──

    private void term(Change c, ScreenTerm term) {
        if (!c.touched("renewCardId") || term.getScreenId() == null) return;
        boolean on = term.getRenewCardId() != null;
        if (on == (c.before().get("renewCardId") != null)) return; // só trocou de cartão
        note(List.of("renew", term.getScreenId()), AuditKind.MONEY, term.getOrganizationId(), term.getScreenId(),
                (on ? "Ligou" : "Desligou") + " a renovação automática da TV " + c.read("screen", "name", term.getScreenId()));
    }

    private void request(Change c, PointRequest r) {
        if (c.isDelete() || c.isUpdate() && !c.touched("status")) return;
        UUID owner = c.ref("organization");
        if (r.isDeclined()) {
            bought = true;
            whole(r.getId(), AuditKind.MONEY, owner, r.getId(), "O pagamento não passou");
        } else if (r.isApproved()) {
            bought = true;
            int added = r.getQuantity() - r.getRenewed();
            String text = Stream.of(added == 0 ? null : "Contratou " + tvs(added), r.getRenewed() == 0 ? null
                            : (added == 0 ? "Renovou " : "renovou ") + tvs(r.getRenewed()))
                    .filter(Objects::nonNull).collect(Collectors.joining(" e "));
            whole(r.getId(), AuditKind.MONEY, owner, r.getId(),
                    text + (r.getMonths() == null ? "" : " por " + PeriodDiscounts.label(r.getMonths())));
        } else {
            return;
        }
        if (r.getAddedCents() != null) {
            notes.get(r.getId()).details.add(Money.format(r.getAddedCents()) + (r.getPaidWith() == null ? "" : ", " + r.getPaidWith()));
        }
    }

    private static String tvs(int n) {
        return n == 1 ? "1 TV" : n + " TVs";
    }

    private void pricing(Change c, UUID organizationId, String text) {
        List<String> details = new ArrayList<>(describe(c, PRICE));
        PeriodDiscounts before = (PeriodDiscounts) c.before().get("periods");
        PeriodDiscounts after = (PeriodDiscounts) c.after().get("periods");
        for (int months : PeriodDiscounts.PERIODS) {
            Integer old = before == null ? null : before.percent(months);
            Integer now = after == null ? null : after.percent(months);
            if (!Objects.equals(old, now)) details.add(sentence("Desconto por " + PeriodDiscounts.label(months), percent(old), percent(now)));
        }
        changed(List.of("price", String.valueOf(organizationId)), AuditKind.MONEY, organizationId, null, text, details);
    }

    private static String percent(Integer value) {
        return value == null ? null : value + "%";
    }

    private void card(Change c, PaymentCard card) {
        if (c.isUpdate()) return;
        note(card.getId(), AuditKind.MONEY, c.ref("organization"), null,
                (c.isInsert() ? "Guardou o cartão " : "Excluiu o cartão ") + card.getLabel());
    }

    // ── Usuários e organizações ──

    private void invite(Change c, OrganizationInvite invite) {
        UUID owner = c.ref("organization");
        String who = invite.getName() == null || invite.getName().isBlank() ? invite.getEmail() : invite.getName();
        if (c.isInsert()) {
            note(invite.getId(), AuditKind.USER, owner, null, "Convidou " + who).details.add(describe(invite.access()));
        } else if (c.isUpdate()) {
            note(invite.getId(), AuditKind.USER, owner, null, "Enviou de novo o convite de " + who);
        } else {
            note(List.of("cancel", invite.getId()), AuditKind.USER, owner, null, "Cancelou o convite de " + who);
        }
    }

    private void member(Change c, OrganizationUser member) {
        UUID owner = member.getId().getOrganizationId();
        UUID userId = member.getId().getUserId();
        String name = c.read("app_user", "name", userId);
        if (c.isInsert()) {
            joined = true;
            if (created.contains(owner)) notes.get(owner).details.add("Administrador: " + name);
            else note(List.of("join", userId), AuditKind.USER, owner, null, c.read("app_user", "email", userId).equals(AuditTrail.actor()) || newcomer != null
                    ? "Aceitou o convite" : "Colocou " + name + " na organização").details.add(describe(member.access()));
        } else if (c.isDelete()) {
            note(List.of("leave", userId), AuditKind.USER, owner, null, "Tirou " + name + " da organização");
        } else {
            if (c.touched("role", "permissions", "monthlyLimitCents")) {
                List<String> details = new ArrayList<>();
                String before = can(c.before());
                String after = can(c.after());
                if (!before.equals(after)) details.add(sentence("Acesso", before, after));
                if (c.touched("monthlyLimitCents")) {
                    details.add(sentence("Limite por mês", format("monthlyLimitCents", c.before().get("monthlyLimitCents")),
                            format("monthlyLimitCents", c.after().get("monthlyLimitCents"))));
                }
                changed(List.of("access", userId), AuditKind.USER, owner, null, "Mudou o acesso de " + name, details);
            }
            if (c.touched("getsAlerts")) {
                changed(List.of("alert", owner), AuditKind.SCREEN, owner, null, ALERT,
                        List.of(name + (member.isGettingAlerts() ? " passou a receber" : " deixou de receber")));
            }
        }
    }

    private static final String ALERT = "Mudou o aviso de TV fora do ar";

    @SuppressWarnings("unchecked")
    private static String can(Map<String, Object> state) {
        String role = String.valueOf(state.get("role"));
        return describe(new Access(role.equals("OWNER") || role.equals("ADMIN"), (Set<Permission>) state.get("permissions"), null));
    }

    private static String describe(Access access) {
        if (access.administrator()) return "Administrador";
        String can = Arrays.stream(Permission.values()).filter(access::can).map(Permission::getLabel).collect(Collectors.joining(", "));
        return can.isEmpty() ? "Só olha" : can;
    }

    private void organization(Change c, Organization o) {
        UUID id = o.getId();
        if (c.isInsert()) {
            created.add(id);
            whole(id, AuditKind.OTHER, id, null, "Cadastrou a organização " + o.getName());
        } else if (c.isUpdate() && !created.contains(id)) {
            changed(id, AuditKind.OTHER, id, null, "Mudou a organização " + o.getName(), describe(c, fields("name", "Nome", "logoVersion", "!Logo trocado")));
            changed(List.of("limit", id), AuditKind.MONEY, id, null, "Mudou a quantidade de TVs de " + o.getName(), describe(c, fields("screenLimit", "TVs")));
            changed(List.of("services", id), AuditKind.MONEY, id, null, "Mudou os serviços à parte de " + o.getName(), describe(c, fields("roadTraffic", "Trânsito por região", "premiumAds", "Anúncios premium", "googleReviews", "Avaliações do Google")));
            if (c.touched("alertMinutes")) {
                changed(List.of("alert", id), AuditKind.SCREEN, id, null, ALERT, List.of(o.getAlertMinutes() == null ? "Desligado"
                        : "Depois de " + (o.getAlertMinutes() == 60 ? "1 hora" : o.getAlertMinutes() + " minutos")));
            }
        }
    }

    private void user(Change c, AppUser user) {
        boolean password = c.touched("passwordHash") && user.hasAccess();
        if (AuditTrail.actor() == null && (c.isInsert() && user.hasAccess() || password)) newcomer = user.getEmail();
        if (!c.isUpdate()) return;
        List<String> details = new ArrayList<>(describe(c, fields("name", "Nome", "email", "E-mail", "active", "Conta ativa")));
        if (password) details.add("Senha trocada");
        changed(user.getId(), AuditKind.USER, onlyOrganizationOf(c, user.getId()), null, "Mudou a conta de " + user.getName(), details);
    }

    private static UUID onlyOrganizationOf(Change c, UUID userId) {
        return c.session().doReturningWork(connection -> {
            try (var query = connection.prepareStatement("select organization_id from organization_user where user_id = ? limit 2")) {
                query.setObject(1, userId);
                try (var rows = query.executeQuery()) {
                    UUID first = rows.next() ? rows.getObject(1, UUID.class) : null;
                    return rows.next() ? null : first;
                }
            }
        });
    }

    private void message(Change c, ContactMessage message) {
        if (c.isInsert() && message.getAdStanding() != null) {
            note(message.getId(), AuditKind.AD, null, null, "Pediu um anúncio para a equipe, por " + message.getName());
        } else if (c.touched("answered")) {
            note(message.getId(), AuditKind.OTHER, null, null, "Marcou como " + (message.isAnswered() ? "" : "não ") + "respondida a mensagem de " + message.getName());
        } else if (c.isDelete()) {
            note(message.getId(), AuditKind.OTHER, null, null, "Excluiu a mensagem de " + message.getName());
        }
    }

    // ── O fim ──

    /** Junta o que só faz sentido visto inteiro e escreve. */
    void write(JdbcOperations jdbc) {
        Set<UUID> rearranged = new HashSet<>();
        slots(placed, true, rearranged);
        slots(removed, false, rearranged);
        rearranged.forEach(screen -> notes.remove(List.of("order", screen))); // a ordem mudou só por causa do que entrou ou saiu
        if (!birthdays.isEmpty()) {
            Note note = note("birthdays", AuditKind.AD, birthdaysOf, null, birthdays.size() == 1
                    ? "Incluiu o aniversário de " + birthdays.getFirst() : "Incluiu " + birthdays.size() + " aniversários");
            if (birthdays.size() > 1) note.details.add(cut(String.join(", ", birthdays), 400));
        }
        String actor = newcomer != null ? newcomer : AuditTrail.actor();
        notes.forEach((key, note) -> {
            String what = key instanceof List<?> parts ? String.valueOf(parts.getFirst()) : "";
            if (AuditTrail.isQuiet(note.subject) || bought && (what.equals("limit") || what.equals("renew")) || joined && what.equals("cancel")) return;
            AuditTrail.write(jdbc, actor, note.kind, note.organizationId, note.text,
                    note.details.isEmpty() ? null : String.join("\n", note.details), note.subject);
        });
    }

    private void slots(List<Slot> slots, boolean in, Set<UUID> rearranged) {
        Map<UUID, List<Slot>> byAd = slots.stream().collect(Collectors.groupingBy(Slot::adId, LinkedHashMap::new, Collectors.toList()));
        byAd.forEach((adId, list) -> {
            list.forEach(s -> rearranged.add(s.screenId()));
            Note ad = notes.get(adId);
            String tvs = (list.size() == 1 ? "a TV " : "as TVs ") + list.stream().map(Slot::screen).sorted().collect(Collectors.joining(", "));
            if (ad != null && ad.whole) {
                ad.details.add(in ? "N" + tvs : "Estava em " + tvs(list.size()));
            } else {
                Slot first = list.getFirst();
                note(List.of(in ? "placed" : "removed", adId), AuditKind.AD, first.organizationId(), adId,
                        (in ? "Colocou " : "Tirou ") + titles.get(adId) + (in ? " n" : " d") + tvs);
            }
        });
    }

    // ── Campos ──

    private static Map<String, String> fields(String... pairs) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) fields.put(pairs[i], pairs[i + 1]);
        return fields;
    }

    /** "Preço: de R$ 18,90 para R$ 16,90". No que foi criado, só o valor novo. */
    private static List<String> describe(Change c, Map<String, String> fields) {
        List<String> lines = new ArrayList<>();
        fields.forEach((field, label) -> {
            Object old = c.before().get(field);
            Object now = c.after().get(field);
            if (Objects.equals(old, now)) return;
            lines.add(label.startsWith("!") ? label.substring(1) : sentence(label, format(field, old), format(field, now)));
        });
        return lines;
    }

    private static String sentence(String label, String old, String now) {
        return label + ": " + (old == null ? now : now == null ? "ficou sem, era " + old : "de " + old + " para " + now);
    }

    private static String format(String field, Object value) {
        return switch (value) {
            case null -> null;
            case Boolean b -> b ? "sim" : "não";
            case LocalTime t -> Moments.hour(t);
            case LocalDate d -> d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            case LocalDateTime d -> d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
            case Number n when field.endsWith("Cents") -> Money.format(n);
            case Enum<?> e -> label(e);
            default -> cut(value.toString().replaceAll("\\s+", " "), 120);
        };
    }

    /** Quase todos os tipos do AdScreen têm o nome que aparece na tela. */
    private static String label(Enum<?> value) {
        try {
            return String.valueOf(value.getDeclaringClass().getMethod("getLabel").invoke(value));
        } catch (ReflectiveOperationException e) {
            return switch (value.name()) {
                case "LYING" -> "deitada";
                case "STANDING_LEFT" -> "em pé, topo à esquerda";
                case "STANDING_RIGHT" -> "em pé, topo à direita";
                default -> value.name().toLowerCase(Locale.ROOT);
            };
        }
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max - 1) + "…" : text;
    }
}
