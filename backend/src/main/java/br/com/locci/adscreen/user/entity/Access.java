package br.com.locci.adscreen.user.entity;

import java.util.Set;

/**
 * O que uma pessoa pode em uma organização. O administrador pode tudo, sem limite de gasto.
 * monthlyLimitCents só existe com a permissão de contratar; nulo é sem limite.
 */
public record Access(boolean administrator, Set<Permission> permissions, Integer monthlyLimitCents) {

    public static final Access ADMINISTRATOR = new Access(true, Set.of(), null);

    public Access {
        permissions = administrator ? Set.of() : Set.copyOf(permissions);
        if (administrator || !permissions.contains(Permission.POINTS)) monthlyLimitCents = null;
        if (monthlyLimitCents != null && monthlyLimitCents < 0) {
            throw new IllegalArgumentException("O limite por mês não pode ser negativo.");
        }
    }

    public boolean can(Permission permission) {
        return administrator || permissions.contains(permission);
    }

    /** Ninguém dá, muda ou tira de alguém o que não tem. */
    public boolean covers(Access other) {
        if (administrator) return true;
        return !other.administrator && permissions.containsAll(other.permissions)
                && (monthlyLimitCents == null || !other.can(Permission.POINTS)
                    || other.monthlyLimitCents != null && other.monthlyLimitCents <= monthlyLimitCents);
    }
}
