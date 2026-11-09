package com.valley.ubicate.dto;

import java.time.LocalTime;

public final class FranjaImportDtos {
    private FranjaImportDtos() {}

    public record FilaFranja(
            int fila,
            String sede,
            String plan,
            String jornada,
            Integer semestre,
            String codigoAsignatura,
            String nombreAsignatura,
            Boolean virtual,
            Integer cupo,
            boolean requiereSalaSistemas,
            String docente,
            Integer diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin,
            String franja,
            String salon) {}

    public record Creada(int totalGrupos, int totalFranjas, int conSalon, int sinSalon, int virtuales) {}
}
