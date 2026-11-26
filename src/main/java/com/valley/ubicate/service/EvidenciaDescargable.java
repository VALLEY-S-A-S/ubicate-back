package com.valley.ubicate.service;

import org.springframework.core.io.Resource;

public record EvidenciaDescargable(Resource recurso, String tipoArchivo, String nombreArchivo) {}
