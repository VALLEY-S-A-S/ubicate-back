package com.valley.ubicate.controller;

import com.valley.ubicate.dto.UnidadImportacionDtos.Preview;
import com.valley.ubicate.dto.UnidadImportacionDtos.ResultadoAplicar;
import com.valley.ubicate.service.UnidadImportacionService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/unidades")
public class UnidadImportacionController {

    private final UnidadImportacionService service;

    public UnidadImportacionController(UnidadImportacionService service) {
        this.service = service;
    }

    @GetMapping("/plantilla")
    public ResponseEntity<byte[]> plantilla() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=plantilla-unidades.xlsx")
                .body(service.plantilla());
    }

    @PostMapping(value = "/importar/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Preview> preview(@RequestPart("archivo") MultipartFile archivo) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.preview(archivo));
    }

    @PostMapping(value = "/importar/aplicar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResultadoAplicar> aplicar(@RequestPart("archivo") MultipartFile archivo) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.aplicar(archivo));
    }
}
