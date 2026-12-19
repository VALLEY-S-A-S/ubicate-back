package com.valley.ubicate.dto;

import java.time.LocalDate;
import java.util.List;

// Respuestas del historial de trazabilidad de reservas y reportes.
public final class HistorialDtos {
    private HistorialDtos() {}

    public record Conteo(String etiqueta, long total) {}
    public record PuntoMes(String mes, long total) {}
    public record UsoEspacio(Integer espacioId, String nombre, String bloque, long total, double horas) {}
    // Persona que realizó reservas o asignó clases, con su rol y horas asociadas.
    public record Reservante(String nombre, String rol, long total, double horas) {}
    // Persona que completó reportes, global o desglosado por tipo de anomalía.
    public record Completador(String nombre, String rol, long total) {}
    public record CompletadorAnomalia(String nombre, String anomalia, long total) {}
    // Elemento del inventario más dañado, con los espacios donde se reportó.
    public record ElementoDano(String etiqueta, long total, String espacios, String tipos) {}

    // Qué contendrá el Excel descargado: solo agregados, solo filas o ambos.
    public enum Alcance { RESUMEN, DETALLE, TODO }

    public record ReservasResumen(LocalDate desde, LocalDate hasta,
                                  long total, long canceladas, long liberadas, double horas,
                                  List<UsoEspacio> topEspacios, List<Reservante> topSolicitantes,
                                  List<Reservante> topAsignadores, List<Conteo> porEstado,
                                  List<Conteo> porRol, List<Conteo> porHora, List<PuntoMes> porMes) {}

    public record ReportesResumen(LocalDate desde, LocalDate hasta,
                                  long total, long pendientes, long completados,
                                  List<ElementoDano> topElementos, List<Completador> topCompletadores,
                                  List<CompletadorAnomalia> completadoresPorAnomalia,
                                  List<Conteo> porTipo, List<Conteo> porEstado,
                                  List<UsoEspacio> topEspacios, List<PuntoMes> porMes) {}
}
