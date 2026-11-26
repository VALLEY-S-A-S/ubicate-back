-- HU-33: evidencias nuevas en Cloudinary; las antiguas conservan ruta_archivo.
ALTER TABLE evidencia_reporte
    ADD COLUMN IF NOT EXISTS public_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS formato VARCHAR(10),
    ADD COLUMN IF NOT EXISTS url_segura VARCHAR(1000);

ALTER TABLE evidencia_reporte
    ALTER COLUMN ruta_archivo DROP NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS idx_evidencia_reporte_public_id
    ON evidencia_reporte(public_id)
    WHERE public_id IS NOT NULL;
