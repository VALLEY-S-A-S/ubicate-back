package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "categoria_elemento")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoriaElemento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @Column(name = "nombre", unique = true, nullable = false)
    private String nombre;

    @Column(name = "color")
    private String color;

    @Column(name = "icono")
    private String icono;

    @Column(name = "activo", nullable = false)
    @Builder.Default
    private Boolean activo = true;
}