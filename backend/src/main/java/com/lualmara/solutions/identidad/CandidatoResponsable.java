package com.lualmara.solutions.identidad;

public record CandidatoResponsable(String id, String usuario, String nombre, long solicitudesActivas,
                                  int limite, boolean recomendado) {
}
