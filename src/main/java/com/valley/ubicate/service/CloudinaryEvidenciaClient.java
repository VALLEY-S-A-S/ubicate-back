package com.valley.ubicate.service;

public interface CloudinaryEvidenciaClient {

    Subida subir(byte[] contenido);

    byte[] descargar(String publicId, String formato);

    // true cuando Cloudinary confirmo el borrado (o ya no existia).
    boolean eliminar(String publicId);

    record Subida(String publicId, String formato, String tipoArchivo, String urlSegura) {}
}
