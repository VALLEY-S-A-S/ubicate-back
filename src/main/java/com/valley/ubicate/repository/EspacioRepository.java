package com.valley.ubicate.repository;

import com.valley.ubicate.model.Espacio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EspacioRepository extends JpaRepository<Espacio, Integer> {

    //@esteban moreno
    //lista paginada con filtros opcionales; los null se ignoran y los valores
    //se combinan con AND. bloque se filtra via el join implicito piso.bloque
    @Query("""
            SELECT e FROM Espacio e
            WHERE (:sedeId IS NULL OR e.sede.id = :sedeId)
              AND (:tipoEspacioId IS NULL OR e.tipoEspacio.id = :tipoEspacioId)
              AND (:pisoId IS NULL OR e.piso.id = :pisoId)
              AND (:bloqueId IS NULL OR e.piso.bloque.id = :bloqueId)
            """)
    Page<Espacio> filtrarEspacios(
            @Param("sedeId") Integer sedeId,
            @Param("tipoEspacioId") Integer tipoEspacioId,
            @Param("pisoId") Integer pisoId,
            @Param("bloqueId") Integer bloqueId,
            Pageable pageable);

    //@esteban moreno
    //indica si la sede tiene al menos un espacio, para distinguir 404 (sede
    //vacia) de 200 con pagina vacia (filtro sin coincidencias)
    boolean existsBySedeId(Integer sedeId);

    boolean existsBySedeIdAndCodigo(Integer sedeId, String codigo);

    boolean existsBySedeIdAndCodigoAndIdNot(Integer sedeId, String codigo, Integer id);
}
