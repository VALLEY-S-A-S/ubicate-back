package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "evidencia_reporte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvidenciaReporte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporte_id", nullable = false)
    private Reporte reporte;

    @Column(name = "ruta_archivo")
    private String rutaArchivo;

    @Column(name = "public_id", length = 255)
    private String publicId;

    @Column(name = "formato", length = 10)
    private String formato;

    @Column(name = "url_segura", length = 1000)
    private String urlSegura;

    @Column(name = "tipo_archivo", nullable = false)
    private String tipoArchivo;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    // Nulo mientras la imagen siga disponible en Cloudinary.
    @Column(name = "expirada_en")
    private LocalDateTime expiradaEn;
}