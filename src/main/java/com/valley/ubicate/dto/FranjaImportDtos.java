package com.valley.ubicate.dto;

import java.time.LocalTime;
import java.util.List;

public final class FranjaImportDtos {
    private FranjaImportDtos() {}

    public record FilaFranja(
            int fila,
            String sede,
            String plan,
            String jornada,
            Integer semestre,
            String codigoAsignatura,
            String numeroGrupo,
            String nombreAsignatura,
            Boolean virtual,
            Integer cupo,
            boolean requiereSalaSistemas,
            String docente,
            Integer diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin,
            String franja,
            String salon,
            String lugar) {}

    public record Creada(int totalGrupos, int totalFranjas, int conSalon, int sinSalon,
                         int virtuales, int filasOmitidas, List<Integer> detalleFilasOmitidas,
                         List<Integer> detalleColisiones,
                         int cambiosPuntualesSinEfecto) {}
}
