package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.screen.entity.ScreenMount;

import java.time.LocalTime;

/** O cadastro da TV, com os campos como foram digitados. */
public record ScreenRegistration(String name, String place, String city, LocalTime opensAt, LocalTime closesAt,
                                 ScreenMount mount, String address) {

    /** Uma TV deitada. */
    public ScreenRegistration(String name, String place, String city, LocalTime opensAt, LocalTime closesAt) {
        this(name, place, city, opensAt, closesAt, ScreenMount.LYING);
    }

    public ScreenRegistration(String name, String place, String city, LocalTime opensAt, LocalTime closesAt, ScreenMount mount) {
        this(name, place, city, opensAt, closesAt, mount, null);
    }
}
