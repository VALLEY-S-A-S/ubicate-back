package com.valley.ubicate.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.*;

@Entity
@Table(name = "configuracion_inicial")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfiguracionInicial {
    public static final int ID = 1;

    @Id
    private Integer id;

    @Column(nullable = false)
    private boolean completada;

    @Column(name = "completada_en")
    private LocalDateTime completadaEn;
}
