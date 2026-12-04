package com.valley.ubicate.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.valley.ubicate.model.Espacio;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EspacioRepository extends JpaRepository<Espacio, Integer> {

    @Query("SELECT e FROM Espacio e JOIN FETCH e.tipoEspacio WHERE e.id = :id")
    Optional<Espacio> findByIdConTipoEspacio(@Param("id") Integer id);

    //@HU-25 - bloqueo pesimista de los salones implicados en una escritura.
    //Los ids llegan ya ordenados de forma estable para que todas las
    //transacciones tomen los candados en el mismo orden y no haya deadlocks.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Espacio e WHERE e.id IN :ids ORDER BY e.id")
    List<Espacio> bloquearPorIds(@Param("ids") Collection<Integer> ids);

    //@esteban moreno
    //lista paginada con filtros opcionales; los null se ignoran y los valores
    //se combinan con AND. bloque se filtra via el join implicito piso.bloque.
    //q busca por nombre o codigo de forma insensible a mayusculas
    //@esteban moreno
    //LEFT JOIN en piso/bloque para que los espacios sin piso (p.ej. canchas)
    //tambien aparezcan en el listado en vez de quedar excluidos por el join
    @Query("""
            SELECT e FROM Espacio e
            LEFT JOIN e.piso p
            LEFT JOIN p.bloque b
            WHERE (:sedeId IS NULL OR e.sede.id = :sedeId)
              AND (:tipoEspacioId IS NULL OR e.tipoEspacio.id = :tipoEspacioId)
              AND (:pisoId IS NULL OR p.id = :pisoId)
              AND (:bloqueId IS NULL OR b.id = :bloqueId)
              AND (:q IS NULL
                    OR LOWER(e.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(e.codigo) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%')))
            """)
    Page<Espacio> filtrarEspacios(
            @Param("sedeId") Integer sedeId,
            @Param("tipoEspacioId") Integer tipoEspacioId,
            @Param("pisoId") Integer pisoId,
            @Param("bloqueId") Integer bloqueId,
            @Param("q") String q,
            Pageable pageable);

    //@lady vidal
    //consulta los espacios del horario con JOIN FETCH de tipo, piso y bloque
    //para que el service no dispare una consulta extra por cada espacio (N+1).
    //Los filtros son opcionales y se combinan con AND.
    @Query("""
            SELECT e FROM Espacio e
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque b
            JOIN FETCH e.tipoEspacio t
            WHERE e.sede.id = :sedeId
              AND (:tipoEspacioId IS NULL OR t.id = :tipoEspacioId)
              AND (:pisoId IS NULL OR p.id = :pisoId)
              AND (:bloqueId IS NULL OR b.id = :bloqueId)
              AND (:q IS NULL
                    OR LOWER(e.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(e.codigo) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%')))
            """)
    List<Espacio> filtrarEspaciosParaHorario(
            @Param("sedeId") Integer sedeId,
            @Param("tipoEspacioId") Integer tipoEspacioId,
            @Param("pisoId") Integer pisoId,
            @Param("bloqueId") Integer bloqueId,
            @Param("q") String q);

    //@esteban moreno
    //indica si la sede tiene al menos un espacio, para distinguir 404 (sede
    //vacia) de 200 con pagina vacia (filtro sin coincidencias)
    boolean existsBySedeId(Integer sedeId);

    boolean existsBySedeIdAndCodigo(Integer sedeId, String codigo);

    java.util.Optional<Espacio> findBySedeIdAndCodigo(Integer sedeId, String codigo);

    boolean existsBySedeIdAndCodigoAndIdNot(Integer sedeId, String codigo, Integer id);

    @Query("SELECT e FROM Espacio e WHERE lower(e.codigo) IN :codigos")
    List<Espacio> buscarPorCodigos(@Param("codigos") Collection<String> codigos);
}
