package com.valley.ubicate.service;

public interface CloudinaryEvidenciaClient {

    Subida subir(byte[] contenido);

    byte[] descargar(String publicId, String formato);

    void eliminar(String publicId);

    record Subida(String publicId, String formato, String tipoArchivo, String urlSegura) {}
}
