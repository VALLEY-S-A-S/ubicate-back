package com.valley.ubicate.service;

import com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila;
import com.valley.ubicate.dto.UnidadImportacionDtos.EstadoUnidad;
import com.valley.ubicate.dto.UnidadImportacionDtos.FilaUnidad;
import com.valley.ubicate.dto.UnidadImportacionDtos.Lectura;
import com.valley.ubicate.dto.UnidadImportacionDtos.Preview;
import com.valley.ubicate.dto.UnidadImportacionDtos.ResultadoAplicar;
import com.valley.ubicate.dto.UnidadImportacionDtos.UnidadActualizada;
import com.valley.ubicate.dto.UnidadImportacionDtos.UnidadImportada;
import com.valley.ubicate.model.CategoriaElemento;
import com.valley.ubicate.model.ElementoCatalogo;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.UnidadElemento;
import com.valley.ubicate.repository.CategoriaElementoRepository;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.UnidadElementoRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class UnidadImportacionService {

    private final UnidadesExcel excel;
    private final UnidadElementoRepository unidades;
    private final CategoriaElementoRepository categorias;
    private final ElementoCatalogoRepository elementos;
    private final EspacioRepository espacios;

    public UnidadImportacionService(UnidadesExcel excel, UnidadElementoRepository unidades,
            CategoriaElementoRepository categorias, ElementoCatalogoRepository elementos,
            EspacioRepository espacios) {
        this.excel = excel;
        this.unidades = unidades;
        this.categorias = categorias;
        this.elementos = elementos;
        this.espacios = espacios;
    }

    public byte[] plantilla() {
        return excel.plantilla();
    }

    @Transactional(readOnly = true)
    public Preview preview(MultipartFile archivo) {
        Plan plan = construirPlan(excel.leer(archivo));
        var aCrear = plan.crear().stream()
                .map(c -> new UnidadImportada(c.codigo(), c.elemento().getNombre(), c.espacio().getCodigo()))
                .toList();
        var aActualizar = plan.actualizar().stream()
                .map(a -> new UnidadActualizada(a.unidad().getCodigo(),
                        new EstadoUnidad(a.unidad().getElemento().getNombre(),
                                a.unidad().getEspacio().getCodigo(), a.unidad().isActivo()),
                        new EstadoUnidad(a.elemento().getNombre(), a.espacio().getCodigo(), a.activo())))
                .toList();
        return new Preview(aCrear, aActualizar, plan.sinCambios(), List.copyOf(plan.errores()));
    }

    @Transactional
    public ResultadoAplicar aplicar(MultipartFile archivo) {
        Plan plan = construirPlan(excel.leer(archivo));
        // Si alguna fila no se puede resolver, no se escribe nada: la carga es atómica.
        if (!plan.errores().isEmpty()) {
            return new ResultadoAplicar(0, 0, List.copyOf(plan.errores()));
        }
        var nuevas = plan.crear().stream()
                .map(c -> UnidadElemento.builder()
                        .codigo(c.codigo())
                        .elemento(c.elemento())
                        .espacio(c.espacio())
                        .activo(c.activo())
                        .notas(c.notas())
                        .build())
                .toList();
        if (!nuevas.isEmpty()) unidades.saveAll(nuevas);
        for (var actualizacion : plan.actualizar()) {
            actualizacion.unidad().setElemento(actualizacion.elemento());
            actualizacion.unidad().setEspacio(actualizacion.espacio());
            actualizacion.unidad().setActivo(actualizacion.activo());
            actualizacion.unidad().setNotas(actualizacion.notas());
        }
        if (!plan.actualizar().isEmpty()) {
            unidades.saveAll(plan.actualizar().stream().map(Actualizar::unidad).toList());
        }
        unidades.flush();
        return new ResultadoAplicar(nuevas.size(), plan.actualizar().size(), List.of());
    }

    private Plan construirPlan(Lectura lectura) {
        var errores = new ArrayList<ErrorFila>(lectura.errores());
        var filas = lectura.filas();
        if (filas.isEmpty()) return new Plan(List.of(), List.of(), 0, errores);

        Map<String, CategoriaElemento> categoriasPorNombre = categorias.findAllByOrderByNombre().stream()
                .collect(Collectors.toMap(c -> UnidadesExcel.normalizar(c.getNombre()), c -> c, (a, b) -> a));
        Map<String, ElementoCatalogo> elementosPorCategoria = elementos.listarTodos().stream()
                .collect(Collectors.toMap(e -> claveElemento(e.getCategoria().getId(), e.getNombre()),
                        e -> e, (a, b) -> a));

        Set<String> codigosEspacio = filas.stream()
                .map(f -> claveEspacio(f.espacio()))
                .collect(Collectors.toSet());
        Map<String, List<Espacio>> espaciosPorCodigo = espacios.buscarPorCodigos(codigosEspacio).stream()
                .collect(Collectors.groupingBy(e -> claveEspacio(e.getCodigo())));

        Set<String> codigosUnidad = filas.stream().map(FilaUnidad::codigo).collect(Collectors.toSet());
        Map<String, UnidadElemento> unidadesPorCodigo = unidades.findByCodigoIn(codigosUnidad).stream()
                .collect(Collectors.toMap(UnidadElemento::getCodigo, u -> u, (a, b) -> a));

        var crear = new ArrayList<Crear>();
        var actualizar = new ArrayList<Actualizar>();
        int sinCambios = 0;

        for (var fila : filas) {
            var categoria = categoriasPorNombre.get(UnidadesExcel.normalizar(fila.categoria()));
            if (categoria == null) {
                errores.add(new ErrorFila(fila.fila(),
                        "La categoría '" + fila.categoria() + "' no existe."));
                continue;
            }
            var elemento = elementosPorCategoria.get(claveElemento(categoria.getId(), fila.elemento()));
            if (elemento == null) {
                errores.add(new ErrorFila(fila.fila(), "El elemento '" + fila.elemento()
                        + "' no existe en la categoría '" + categoria.getNombre() + "'."));
                continue;
            }
            if (!Boolean.TRUE.equals(elemento.getActivo())) {
                errores.add(new ErrorFila(fila.fila(),
                        "El elemento '" + elemento.getNombre() + "' está inactivo."));
                continue;
            }
            var coincidencias = espaciosPorCodigo.getOrDefault(claveEspacio(fila.espacio()), List.of());
            if (coincidencias.isEmpty()) {
                errores.add(new ErrorFila(fila.fila(),
                        "El espacio '" + fila.espacio() + "' no existe."));
                continue;
            }
            if (coincidencias.size() > 1) {
                errores.add(new ErrorFila(fila.fila(), "El código de espacio '" + fila.espacio()
                        + "' existe en más de una sede; no se puede resolver sin ambigüedad."));
                continue;
            }
            var espacio = coincidencias.get(0);
            boolean inactivo = "INACTIVO".equals(fila.estado());
            boolean activoExplicito = "ACTIVO".equals(fila.estado());
            var existente = unidadesPorCodigo.get(fila.codigo());
            if (existente == null) {
                boolean activo = !inactivo;
                String notas = inactivo ? fila.notas() : null;
                crear.add(new Crear(fila.codigo(), elemento, espacio, activo, notas));
            } else {
                boolean activoDeseado = inactivo ? false : (activoExplicito ? true : existente.isActivo());
                String notasDeseadas = inactivo ? fila.notas() : (activoExplicito ? null : existente.getNotas());
                boolean cambia = !existente.getElemento().getId().equals(elemento.getId())
                        || !existente.getEspacio().getId().equals(espacio.getId())
                        || existente.isActivo() != activoDeseado
                        || !java.util.Objects.equals(existente.getNotas(), notasDeseadas);
                if (cambia) {
                    actualizar.add(new Actualizar(existente, elemento, espacio, activoDeseado, notasDeseadas));
                } else {
                    sinCambios++;
                }
            }
        }
        return new Plan(List.copyOf(crear), List.copyOf(actualizar), sinCambios, List.copyOf(errores));
    }

    private static String claveElemento(Integer categoriaId, String nombre) {
        return categoriaId + "|" + UnidadesExcel.normalizar(nombre);
    }

    private static String claveEspacio(String codigo) {
        return codigo.trim().toLowerCase(Locale.ROOT);
    }

    private record Crear(String codigo, ElementoCatalogo elemento, Espacio espacio,
            boolean activo, String notas) {}

    private record Actualizar(UnidadElemento unidad, ElementoCatalogo elemento, Espacio espacio,
            boolean activo, String notas) {}

    private record Plan(List<Crear> crear, List<Actualizar> actualizar, int sinCambios,
            List<ErrorFila> errores) {}
}
