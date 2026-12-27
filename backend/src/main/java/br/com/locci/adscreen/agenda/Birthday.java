package br.com.locci.adscreen.agenda;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.UUID;

/** Uma pessoa da empresa. O ano de nascimento não é guardado. */
@Entity
@Table(name = "birthday")
public class Birthday {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    /** Área ou outra informação curta. */
    @Column(name = "note", length = 30)
    private String note;

    @Column(name = "day", nullable = false)
    private int day;

    @Column(name = "month", nullable = false)
    private int month;

    protected Birthday() {
    }

    static Birthday create(UUID organizationId, String name, MonthDay date, String note) {
        Birthday birthday = new Birthday();
        birthday.id = UUID.randomUUID();
        birthday.organizationId = organizationId;
        birthday.name = name;
        birthday.note = note;
        birthday.day = date.getDayOfMonth();
        birthday.month = date.getMonthValue();
        return birthday;
    }

    /** Quem é de 29 de fevereiro comemora no dia 28 nos anos sem o 29. */
    boolean isOn(LocalDate date) {
        return MonthDay.of(month, day).atYear(date.getYear()).equals(date);
    }

    boolean isSame(Birthday other) {
        return name.equalsIgnoreCase(other.name) && day == other.day && month == other.month;
    }

    public UUID getId() { return id; }
    public UUID getOrganizationId() { return organizationId; }
    public String getName() { return name; }
    public String getNote() { return note; }
    public int getDay() { return day; }
    public int getMonth() { return month; }
}
