package br.com.locci.adscreen.screen.service;

import java.time.LocalTime;

/** O cadastro da TV, com os campos como foram digitados. */
public record ScreenRegistration(String name, String place, String city, LocalTime opensAt, LocalTime closesAt) {
}
