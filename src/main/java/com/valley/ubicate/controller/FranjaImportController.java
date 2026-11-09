package com.valley.ubicate.controller;

import com.valley.ubicate.dto.FranjaImportDtos.Creada;
import com.valley.ubicate.service.FranjaImportService;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/franjas")
public class FranjaImportController {
    private final FranjaImportService service;

    public FranjaImportController(FranjaImportService service) {
        this.service = service;
    }

    @GetMapping("/plantilla")
    public ResponseEntity<byte[]> plantilla(Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=plantilla-franjas.xlsx")
                .body(service.plantilla(principal.getName()));
    }

    @PostMapping(value = "/importaciones", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Creada> importar(Principal principal, @RequestPart("archivo") MultipartFile archivo) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.importar(principal.getName(), archivo));
    }
}
