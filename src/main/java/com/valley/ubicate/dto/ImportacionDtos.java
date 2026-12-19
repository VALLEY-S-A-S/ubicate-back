package com.valley.ubicate.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class ImportacionDtos {
    private ImportacionDtos() {}
    public record ErrorFila(int fila, String campo, String mensaje) {}
    public record FilaExcel(int fila, String nombre, String correoInstitucional, String rol, String item, String nombres, String apellidos, String cedulaOCodigo, String cargo) {}
    public record Creada(Integer id, int totalUsuarios) {}
    public record FilaResultado(int fila, Integer usuarioId, String nombre, String correoInstitucional,
                                String rol, String estadoUsuario, String estadoCorreo, int intentos, String item, String nombres, String apellidos, String cedulaOCodigo, String cargo,
                                String resultado, boolean activo) {}
    public record Detalle(Integer id, Integer sedeId, LocalDateTime creadaEn, int totalUsuarios,
                          Map<String, Long> correos, List<FilaResultado> filas, String periodo) {}
    public record Reintento(int encolados) {}
}
