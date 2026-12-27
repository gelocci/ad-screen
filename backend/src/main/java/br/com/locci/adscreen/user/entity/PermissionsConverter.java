package br.com.locci.adscreen.user.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** No banco: "ADS,SCREENS". */
@Converter
public class PermissionsConverter implements AttributeConverter<Set<Permission>, String> {

    @Override
    public String convertToDatabaseColumn(Set<Permission> permissions) {
        return permissions == null ? "" : permissions.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    @Override
    public Set<Permission> convertToEntityAttribute(String text) {
        return text == null || text.isBlank() ? Set.of()
                : Arrays.stream(text.split(",")).map(Permission::valueOf).collect(Collectors.toUnmodifiableSet());
    }
}
