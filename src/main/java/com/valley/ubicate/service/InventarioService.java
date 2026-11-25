package com.valley.ubicate.service;

import com.valley.ubicate.dto.InventarioItemResponse;
import com.valley.ubicate.exception.ElementoInactivoException;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.CategoriaElemento;
import com.valley.ubicate.model.ElementoCatalogo;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.InventarioEspacio;
import com.valley.ubicate.model.InventarioEspacioId;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.InventarioEspacioRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InventarioService {

    private final InventarioEspacioRepository inventarios;
    private final ElementoCatalogoRepository elementos;
    private final EspacioRepository espacios;

    public InventarioService(InventarioEspacioRepository inventarios,
            ElementoCatalogoRepository elementos, EspacioRepository espacios) {
        this.inventarios = inventarios;
        this.elementos = elementos;
        this.espacios = espacios;
    }

    @Transactional(readOnly = true)
    public List<InventarioItemResponse> listar(Integer espacioId) {
        if (!espacios.existsById(espacioId)) {
            throw new RecursoNoEncontradoException("Espacio no encontrado");
        }
        return inventarios.findByEspacioId(espacioId).stream().map(this::toItemDto).toList();
    }

    @Transactional
    public InventarioItemResponse agregar(Integer espacioId, Integer elementoId, Integer cantidad) {
        Espacio espacio = espacios.findById(espacioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));
        ElementoCatalogo elemento = elementos.findById(elementoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Elemento no encontrado"));

        if (Boolean.FALSE.equals(elemento.getActivo())) {
            throw new ElementoInactivoException(
                    "El elemento está desactivado y no puede agregarse al inventario.");
        }

        InventarioEspacio inv = inventarios.findOne(espacioId, elementoId).orElse(null);
        if (inv == null) {
            inv = InventarioEspacio.builder()
                    .id(new InventarioEspacioId(espacioId, elementoId))
                    .espacio(espacio)
                    .elemento(elemento)
                    .cantidad(cantidad)
                    .build();
        } else {
            inv.setCantidad(inv.getCantidad() + cantidad);
        }
        return toItemDto(inventarios.saveAndFlush(inv));
    }

    @Transactional
    public InventarioItemResponse actualizarCantidad(Integer espacioId, Integer elementoId, Integer cantidad) {
        InventarioEspacio inv = inventarios.findOne(espacioId, elementoId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "El elemento no está en el inventario del espacio"));
        if (cantidad == 0) {
            inventarios.delete(inv);
            return null;
        }
        if (Boolean.FALSE.equals(inv.getElemento().getActivo()) && cantidad > inv.getCantidad()) {
            throw new ElementoInactivoException(
                    "El elemento está desactivado; solo puedes reducir o retirar su cantidad.");
        }
        inv.setCantidad(cantidad);
        return toItemDto(inventarios.saveAndFlush(inv));
    }

    @Transactional
    public void eliminar(Integer espacioId, Integer elementoId) {
        InventarioEspacio inv = inventarios.findOne(espacioId, elementoId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "El elemento no está en el inventario del espacio"));
        inventarios.delete(inv);
    }

    private InventarioItemResponse toItemDto(InventarioEspacio i) {
        CategoriaElemento cat = i.getElemento().getCategoria();
        return InventarioItemResponse.builder()
                .elementoId(i.getElemento().getId())
                .nombre(i.getElemento().getNombre())
                .categoriaNombre(cat.getNombre())
                .categoriaColor(cat.getColor())
                .categoriaIcono(cat.getIcono())
                .cantidad(i.getCantidad())
                .activo(i.getElemento().getActivo())
                .build();
    }
}
