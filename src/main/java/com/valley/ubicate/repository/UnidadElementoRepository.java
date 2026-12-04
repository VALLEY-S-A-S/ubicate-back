package com.valley.ubicate.repository;

import com.valley.ubicate.model.UnidadElemento;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UnidadElementoRepository extends JpaRepository<UnidadElemento, Integer> {

    @Query("select u from UnidadElemento u "
            + "join fetch u.elemento e join fetch e.categoria "
            + "join fetch u.espacio "
            + "where u.espacio.id = :espacioId order by u.codigo")
    List<UnidadElemento> findByEspacioId(@Param("espacioId") Integer espacioId);

    boolean existsByCodigo(String codigo);

    Optional<UnidadElemento> findByCodigo(String codigo);

    @Query("select u from UnidadElemento u "
            + "join fetch u.elemento e join fetch u.espacio s "
            + "where u.codigo in :codigos")
    List<UnidadElemento> findByCodigoIn(@Param("codigos") Collection<String> codigos);

    long countByEspacioIdAndElementoId(Integer espacioId, Integer elementoId);

    boolean existsByEspacioIdAndElementoId(Integer espacioId, Integer elementoId);

    boolean existsByEspacioIdAndElementoIdAndActivoTrue(Integer espacioId, Integer elementoId);

    @Query("select u from UnidadElemento u "
            + "join fetch u.elemento e join fetch e.categoria "
            + "join fetch u.espacio "
            + "order by u.espacio.codigo, u.codigo")
    List<UnidadElemento> buscarTodas();

    @Query("select u.elemento.id as elementoId, u.elemento.nombre as nombre, "
            + "u.elemento.activo as activo, "
            + "u.elemento.categoria.nombre as categoriaNombre, "
            + "u.elemento.categoria.color as categoriaColor, "
            + "u.elemento.categoria.icono as categoriaIcono, "
            + "count(u) as cantidad "
            + "from UnidadElemento u "
            + "where u.espacio.id = :espacioId and u.activo = true "
            + "group by u.elemento.id, u.elemento.nombre, u.elemento.activo, "
            + "u.elemento.categoria.id, u.elemento.categoria.nombre, "
            + "u.elemento.categoria.color, u.elemento.categoria.icono "
            + "order by u.elemento.nombre")
    List<ResumenElementoInventario> resumenPorEspacio(@Param("espacioId") Integer espacioId);

    interface ResumenElementoInventario {
        Integer getElementoId();

        String getNombre();

        String getCategoriaNombre();

        String getCategoriaColor();

        String getCategoriaIcono();

        Long getCantidad();

        Boolean getActivo();
    }
}
