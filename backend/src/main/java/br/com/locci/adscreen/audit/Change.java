package br.com.locci.adscreen.audit;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.proxy.HibernateProxy;

import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Uma linha criada, mudada ou apagada: os valores de antes e os de depois, pelo nome do campo na entidade. */
record Change(Kind kind, Object entity, Object id, Map<String, Object> before, Map<String, Object> after,
              SharedSessionContractImplementor session) {

    enum Kind { INSERT, UPDATE, DELETE }

    static Map<String, Object> named(String[] names, Object[] values) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; values != null && i < names.length; i++) map.put(names[i], values[i]);
        return map;
    }

    boolean isInsert() { return kind == Kind.INSERT; }
    boolean isUpdate() { return kind == Kind.UPDATE; }
    boolean isDelete() { return kind == Kind.DELETE; }

    boolean touched(String... fields) {
        for (String field : fields) if (touched(field)) return true;
        return false;
    }

    private boolean touched(String field) {
        return isUpdate() && !same(before.get(field), after.get(field));
    }

    private static boolean same(Object a, Object b) {
        return Objects.equals(a, b) || a != null && b != null && idOf(a) != null && Objects.equals(idOf(a), idOf(b));
    }

    /** O valor de agora ou, no que foi apagado, o último. */
    Object value(String field) {
        return isDelete() ? before.get(field) : after.get(field);
    }

    UUID ref(String field) {
        return idOf(value(field));
    }

    /** A identidade de outra entidade, sem buscar a linha dela no banco. */
    static UUID idOf(Object entity) {
        if (entity instanceof HibernateProxy proxy) return (UUID) proxy.getHibernateLazyInitializer().getInternalIdentifier();
        return switch (entity) {
            case br.com.locci.adscreen.organization.entity.Organization o -> o.getId();
            case br.com.locci.adscreen.ad.entity.Ad a -> a.getId();
            case br.com.locci.adscreen.screen.entity.Screen s -> s.getId();
            case br.com.locci.adscreen.user.entity.AppUser u -> u.getId();
            case null, default -> null;
        };
    }

    /** O nome de outra entidade. A leitura é direta no banco porque isto roda no meio da gravação. */
    String read(String table, String column, UUID id) {
        if (id == null) return null;
        return session.doReturningWork(connection -> {
            try (var query = connection.prepareStatement("select " + column + " from " + table + " where id = ?")) {
                query.setObject(1, id);
                try (ResultSet row = query.executeQuery()) {
                    return row.next() ? row.getString(1) : null;
                }
            }
        });
    }
}
