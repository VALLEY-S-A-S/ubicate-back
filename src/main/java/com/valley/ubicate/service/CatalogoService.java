package com.valley.ubicate.service;

import com.valley.ubicate.dto.CategoriaRequest;
import com.valley.ubicate.dto.CategoriaResponse;
import com.valley.ubicate.dto.ElementoCatalogoResponse;
import com.valley.ubicate.dto.ElementoRequest;
import com.valley.ubicate.exception.CategoriaDuplicadaException;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.CategoriaElemento;
import com.valley.ubicate.model.ElementoCatalogo;
import com.valley.ubicate.repository.CategoriaElementoRepository;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogoService {

    private final CategoriaElementoRepository categorias;
    private final ElementoCatalogoRepository elementos;

    public CatalogoService(CategoriaElementoRepository categorias,
            ElementoCatalogoRepository elementos) {
        this.categorias = categorias;
        this.elementos = elementos;
    }

    // ===== Elementos =====

    @Transactional(readOnly = true)
    public List<ElementoCatalogoResponse> buscarElementos(String q, boolean incluirInactivos) {
        String term = (q == null || q.isBlank()) ? null : q.trim();
        List<ElementoCatalogo> lista;
        if (term == null) {
            lista = incluirInactivos ? elementos.listarTodos() : elementos.listarActivos();
        } else {
            lista = incluirInactivos ? elementos.buscarTodos(term) : elementos.buscarActivos(term);
        }
        return lista.stream().map(this::toElementoDto).toList();
    }

    @Transactional
    public ElementoCatalogoResponse crearElemento(ElementoRequest request) {
        CategoriaElemento categoria = categorias.findById(request.getCategoriaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada"));
        ElementoCatalogo elemento = ElementoCatalogo.builder()
                .categoria(categoria)
                .nombre(request.getNombre().trim())
                .activo(true)
                .build();
        return toElementoDto(elementos.saveAndFlush(elemento));
    }

    @Transactional
    public ElementoCatalogoResponse actualizarElemento(Integer id, ElementoRequest request) {
        ElementoCatalogo elemento = elementos.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Elemento no encontrado"));
        CategoriaElemento categoria = categorias.findById(request.getCategoriaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada"));
        elemento.setNombre(request.getNombre().trim());
        elemento.setCategoria(categoria);
        return toElementoDto(elementos.saveAndFlush(elemento));
    }

    @Transactional
    public ElementoCatalogoResponse cambiarEstadoElemento(Integer id, boolean activo) {
        ElementoCatalogo elemento = elementos.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Elemento no encontrado"));
        elemento.setActivo(activo);
        return toElementoDto(elementos.saveAndFlush(elemento));
    }

    // ===== Categorías =====

    @Transactional(readOnly = true)
    public List<CategoriaResponse> listarCategorias(boolean incluirInactivas) {
        List<CategoriaElemento> lista = incluirInactivas
                ? categorias.findAllByOrderByNombre()
                : categorias.findByActivoTrueOrderByNombre();
        return lista.stream().map(this::toCategoriaDto).toList();
    }

    @Transactional
    public CategoriaResponse crearCategoria(CategoriaRequest request) {
        String nombre = request.getNombre().trim();
        categorias.findByNombreIgnoreCase(nombre).ifPresent(c -> {
            throw new CategoriaDuplicadaException();
        });
        CategoriaElemento categoria = CategoriaElemento.builder()
                .nombre(nombre)
                .color(request.getColor())
                .icono(request.getIcono())
                .activo(true)
                .build();
        return toCategoriaDto(categorias.saveAndFlush(categoria));
    }

    @Transactional
    public CategoriaResponse actualizarCategoria(Integer id, CategoriaRequest request) {
        CategoriaElemento categoria = categorias.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada"));
        String nombre = request.getNombre().trim();
        categorias.findByNombreIgnoreCase(nombre)
                .filter(otra -> !otra.getId().equals(id))
                .ifPresent(otra -> {
                    throw new CategoriaDuplicadaException();
                });
        categoria.setNombre(nombre);
        categoria.setColor(request.getColor());
        categoria.setIcono(request.getIcono());
        return toCategoriaDto(categorias.saveAndFlush(categoria));
    }

    @Transactional
    public CategoriaResponse cambiarEstadoCategoria(Integer id, boolean activo) {
        CategoriaElemento categoria = categorias.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría no encontrada"));
        categoria.setActivo(activo);
        return toCategoriaDto(categorias.saveAndFlush(categoria));
    }

    // ===== Mapeos =====

    private ElementoCatalogoResponse toElementoDto(ElementoCatalogo e) {
        return ElementoCatalogoResponse.builder()
                .id(e.getId())
                .nombre(e.getNombre())
                .activo(e.getActivo())
                .categoriaId(e.getCategoria().getId())
                .categoriaNombre(e.getCategoria().getNombre())
                .categoriaColor(e.getCategoria().getColor())
                .categoriaIcono(e.getCategoria().getIcono())
                .build();
    }

    private CategoriaResponse toCategoriaDto(CategoriaElemento c) {
        return CategoriaResponse.builder()
                .id(c.getId())
                .nombre(c.getNombre())
                .color(c.getColor())
                .icono(c.getIcono())
                .activo(c.getActivo())
                .build();
    }
}
