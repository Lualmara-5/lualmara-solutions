package com.lualmara.solutions.dto;

import com.lualmara.solutions.identidad.ResponsableResumen;

import java.util.List;

public record BandejaCoordinacionResponse(
        Pendientes pendientes,
        List<ResponsableResumen> responsables
) {
    public record Pendientes(long porAsignar, long reasignaciones, long porConfirmar) {
    }
}
