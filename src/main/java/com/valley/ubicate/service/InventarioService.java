package com.valley.ubicate.service;

import com.valley.ubicate.dto.InventarioItemResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.UnidadElementoRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventarioService {

    private final UnidadElementoRepository unidades;
    private final EspacioRepository espacios;

    public InventarioService(UnidadElementoRepository unidades, EspacioRepository espacios) {
        this.unidades = unidades;
        this.espacios = espacios;
    }

    @Transactional(readOnly = true)
    public List<InventarioItemResponse> listar(Integer espacioId) {
        if (!espacios.existsById(espacioId)) {
            throw new RecursoNoEncontradoException("Espacio no encontrado");
        }
        return unidades.resumenPorEspacio(espacioId).stream()
                .map(resumen -> InventarioItemResponse.builder()
                        .elementoId(resumen.getElementoId())
                        .nombre(resumen.getNombre())
                        .categoriaNombre(resumen.getCategoriaNombre())
                        .categoriaColor(resumen.getCategoriaColor())
                        .categoriaIcono(resumen.getCategoriaIcono())
                        .cantidad(resumen.getCantidad() == null ? 0 : resumen.getCantidad().intValue())
                        .activo(resumen.getActivo())
                        .build())
                .toList();
    }
}
