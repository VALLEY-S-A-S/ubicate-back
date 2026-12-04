package com.valley.ubicate.service;

import com.valley.ubicate.dto.UnidadElementoActualizarRequest;
import com.valley.ubicate.dto.UnidadElementoCrearRequest;
import com.valley.ubicate.dto.UnidadElementoResponse;
import com.valley.ubicate.exception.ElementoInactivoException;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.UnidadCodigoDuplicadoException;
import com.valley.ubicate.model.CategoriaElemento;
import com.valley.ubicate.model.ElementoCatalogo;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.UnidadElemento;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.UnidadElementoRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UnidadElementoService {

    private final UnidadElementoRepository unidades;
    private final ElementoCatalogoRepository elementos;
    private final EspacioRepository espacios;

    public UnidadElementoService(UnidadElementoRepository unidades,
            ElementoCatalogoRepository elementos, EspacioRepository espacios) {
        this.unidades = unidades;
        this.elementos = elementos;
        this.espacios = espacios;
    }

    @Transactional(readOnly = true)
    public List<UnidadElementoResponse> listar(Integer espacioId) {
        validarEspacio(espacioId);
        return unidades.findByEspacioId(espacioId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public UnidadElementoResponse crear(Integer espacioId, UnidadElementoCrearRequest request) {
        Espacio espacio = buscarEspacio(espacioId);
        ElementoCatalogo elemento = buscarElementoActivo(request.getElementoId());
        String codigo = request.getCodigo().trim();
        if (unidades.existsByCodigo(codigo)) {
            throw new UnidadCodigoDuplicadoException();
        }

        UnidadElemento unidad = UnidadElemento.builder()
                .codigo(codigo)
                .elemento(elemento)
                .espacio(espacio)
                .build();
        return toResponse(unidades.saveAndFlush(unidad));
    }

    @Transactional
    public UnidadElementoResponse actualizar(Integer id, UnidadElementoActualizarRequest request) {
        UnidadElemento unidad = unidades.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Unidad no encontrada"));
        Espacio espacio = buscarEspacio(request.getEspacioId());
        ElementoCatalogo elemento = buscarElementoActivo(request.getElementoId());
        String codigo = request.getCodigo().trim();

        unidades.findByCodigo(codigo)
                .filter(otra -> !otra.getId().equals(id))
                .ifPresent(otra -> {
                    throw new UnidadCodigoDuplicadoException();
                });

        unidad.setCodigo(codigo);
        unidad.setElemento(elemento);
        unidad.setEspacio(espacio);
        return toResponse(unidades.saveAndFlush(unidad));
    }

    @Transactional
    public void eliminar(Integer id) {
        UnidadElemento unidad = unidades.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Unidad no encontrada"));
        unidades.delete(unidad);
    }

    @Transactional
    public UnidadElementoResponse cambiarEstado(Integer id, boolean activo, String nota) {
        UnidadElemento unidad = unidades.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Unidad no encontrada"));
        if (activo) {
            unidad.setActivo(true);
            unidad.setNotas(null);
        } else {
            String motivo = nota == null ? "" : nota.trim();
            if (motivo.isEmpty()) {
                throw new IllegalArgumentException("Debes indicar el motivo de la baja.");
            }
            if (motivo.length() > 300) {
                throw new IllegalArgumentException("El motivo no puede superar los 300 caracteres.");
            }
            unidad.setActivo(false);
            unidad.setNotas(motivo);
        }
        return toResponse(unidades.saveAndFlush(unidad));
    }

    @Transactional(readOnly = true)
    public List<UnidadElementoResponse> listarTodas() {
        return unidades.buscarTodas().stream().map(this::toResponse).toList();
    }

    private void validarEspacio(Integer espacioId) {
        if (!espacios.existsById(espacioId)) {
            throw new RecursoNoEncontradoException("Espacio no encontrado");
        }
    }

    private Espacio buscarEspacio(Integer espacioId) {
        return espacios.findById(espacioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));
    }

    private ElementoCatalogo buscarElementoActivo(Integer elementoId) {
        ElementoCatalogo elemento = elementos.findById(elementoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Elemento no encontrado"));
        if (!Boolean.TRUE.equals(elemento.getActivo())) {
            throw new ElementoInactivoException(
                    "El elemento está desactivado y no puede asignarse a una unidad.");
        }
        return elemento;
    }

    private UnidadElementoResponse toResponse(UnidadElemento unidad) {
        ElementoCatalogo elemento = unidad.getElemento();
        CategoriaElemento categoria = elemento.getCategoria();
        Espacio espacio = unidad.getEspacio();
        return UnidadElementoResponse.builder()
                .unidadId(unidad.getId())
                .codigo(unidad.getCodigo())
                .elementoId(elemento.getId())
                .elementoNombre(elemento.getNombre())
                .categoriaNombre(categoria.getNombre())
                .categoriaColor(categoria.getColor())
                .categoriaIcono(categoria.getIcono())
                .espacioId(espacio.getId())
                .espacioCodigo(espacio.getCodigo())
                .espacioNombre(espacio.getNombre())
                .activo(unidad.isActivo())
                .notas(unidad.getNotas())
                .build();
    }
}
