package com.valley.ubicate.controller;

import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.service.ImportacionUsuariosService;
import java.net.URI;
import java.security.Principal;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/usuarios")
public class ImportacionUsuariosController {
    private final ImportacionUsuariosService service;
    public ImportacionUsuariosController(ImportacionUsuariosService service) { this.service = service; }

    @GetMapping("/plantilla")
    public ResponseEntity<byte[]> plantilla(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=plantilla-usuarios.xlsx")
                .body(service.plantilla(principal.getName()));
    }
    @PostMapping(value = "/importaciones", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Creada> importar(Principal principal, @RequestPart("archivo") MultipartFile archivo) {
        var creada = service.importar(principal.getName(), archivo);
        return ResponseEntity.created(URI.create("/api/admin/usuarios/importaciones/" + creada.id()))
                .cacheControl(CacheControl.noStore()).body(creada);
    }
    @GetMapping("/importaciones/{id}")
    public ResponseEntity<Detalle> detalle(Principal principal, @PathVariable Integer id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.detalle(principal.getName(), id));
    }
    @PostMapping("/importaciones/{id}/reintentar-correos")
    public ResponseEntity<Reintento> reintentar(Principal principal, @PathVariable Integer id) {
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(service.reintentar(principal.getName(), id));
    }
}
