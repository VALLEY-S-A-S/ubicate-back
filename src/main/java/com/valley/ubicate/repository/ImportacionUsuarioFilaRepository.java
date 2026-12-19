package com.valley.ubicate.repository;
import com.valley.ubicate.model.ImportacionUsuarioFila;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface ImportacionUsuarioFilaRepository extends JpaRepository<ImportacionUsuarioFila,Integer> {
    interface ReferenciaFila {
        Integer getId();
        Integer getUsuarioId();
    }
    @org.springframework.data.jpa.repository.Query("select f.id as id, f.usuario.id as usuarioId from ImportacionUsuarioFila f where f.importacion.id = :importacionId order by f.usuario.id")
    java.util.List<ReferenciaFila> findReferenciasParaReintento(@org.springframework.data.repository.query.Param("importacionId") Integer importacionId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"usuario", "usuario.rol"})
    java.util.List<ImportacionUsuarioFila> findByImportacionIdOrderByNumeroFila(Integer importacionId);
    // Un usuario puede estar en varios lotes; el último es el vigente.
    Optional<ImportacionUsuarioFila> findFirstByUsuarioIdOrderByIdDesc(Integer usuarioId);
}
