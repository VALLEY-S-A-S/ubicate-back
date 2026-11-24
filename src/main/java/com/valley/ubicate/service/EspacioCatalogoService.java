package com.valley.ubicate.service;

import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

//crea y recupera espacios a partir del codigo y la ubicacion del libro de
//programacion de salones ("BLOQUE A - 1er Piso"). Lo comparten el seed de
//desarrollo y el importador para que el resultado sea el mismo en los dos.
@Service
public class EspacioCatalogoService {

    private static final List<String> TIPOS_BASE = List.of(
            "Salón", "Sala de sistemas", "Laboratorio", "Cancha", "Gimnasio");

    private final EspacioRepository espacios;
    private final BloqueRepository bloques;
    private final PisoRepository pisos;
    private final TipoEspacioRepository tipos;

    public EspacioCatalogoService(EspacioRepository espacios, BloqueRepository bloques,
            PisoRepository pisos, TipoEspacioRepository tipos) {
        this.espacios = espacios;
        this.bloques = bloques;
        this.pisos = pisos;
        this.tipos = tipos;
    }

    @Transactional
    public Espacio crearSiNoExiste(Sede sede, String codigo, String lugar) {
        String limpio = codigo == null ? "" : codigo.trim();
        Optional<Espacio> existente = espacios.findBySedeIdAndCodigo(sede.getId(), limpio);
        if (existente.isPresent()) {
            Espacio espacio = existente.get();
            Ubicacion ubicacion = leer(lugar);
            if (espacio.getPiso() == null && ubicacion != null && ubicacion.piso() == null
                    && !ubicacion.bloque().isBlank()
                    && !ubicacion.bloque().equalsIgnoreCase(espacio.getNombre())) {
                espacio.setNombre(ubicacion.bloque());
                return espacios.save(espacio);
            }
            return espacio;
        }

        Ubicacion ubicacion = leer(lugar);
        Piso piso = ubicacion == null ? null : resolverPiso(sede, ubicacion.bloque(), ubicacion.piso());
        String nombre = piso == null && ubicacion != null ? ubicacion.bloque() : limpio;

        TipoEspacio tipo = resolverTipo(limpio);
        Espacio espacio = espacios.save(Espacio.builder()
                .sede(sede)
                .piso(piso)
                .tipoEspacio(tipo)
                .codigo(limpio)
                .nombre(nombre)
                .estado(EstadoEspacio.DISPONIBLE)
                .build());
        return espacio;
    }

    private Piso resolverPiso(Sede sede, String nombreBloque, Integer numeroPiso) {
        String normalizado = normalizar(nombreBloque);
        //sin número de piso no hay ubicación utilizable: no se inventa un bloque.
        if (normalizado.isEmpty() || numeroPiso == null) return null;

        Bloque bloque = bloques.findBySedeId(sede.getId()).stream()
                .filter(b -> normalizado.equals(b.getNombreNormalizado()))
                .findFirst()
                .orElseGet(() -> bloques.save(Bloque.builder()
                        .sede(sede)
                        .nombre(nombreBloque.trim())
                        .nombreNormalizado(normalizado)
                        .pisos(numeroPiso)
                        .build()));

        if (bloque.getPisos() < numeroPiso) {
            bloque.setPisos(numeroPiso);
            bloque = bloques.save(bloque);
        }

        pisos.insertarSiNoExiste(bloque.getId(), numeroPiso);
        return pisos.findByBloqueIdAndNumero(bloque.getId(), numeroPiso).orElse(null);
    }

    //sin columna de bloque no hay ubicacion utilizable: se conserva el espacio
    //sin piso para no inventar una ubicacion que el libro no indica.
    private Ubicacion leer(String lugar) {
        if (lugar == null || lugar.isBlank()) return null;
        String[] partes = lugar.split(" - ", 2);
        String bloque = partes[0].trim();
        if (bloque.isEmpty()) return null;
        Integer piso = null;
        if (partes.length > 1) {
            var matcher = java.util.regex.Pattern.compile("(\\d+)").matcher(partes[1]);
            if (matcher.find()) piso = Integer.valueOf(matcher.group(1));
        }
        return new Ubicacion(bloque, piso);
    }

    private TipoEspacio resolverTipo(String codigo) {
        String normalizado = FranjasExcel.normalizar(codigo);
        String buscado;
        if (normalizado.contains("SIS")) buscado = "SALA DE SISTEMAS";
        else if (normalizado.startsWith("LAB")) buscado = "LABORATORIO";
        else if (normalizado.startsWith("CANCHA")) buscado = "CANCHA";
        else if (normalizado.startsWith("GIMNASIO")) buscado = "GIMNASIO";
        else buscado = "SALON";
        return tipos.findAll().stream()
                .filter(t -> FranjasExcel.normalizar(t.getNombre()).equals(buscado))
                .findFirst()
                .orElseGet(() -> tipos.save(TipoEspacio.builder().nombre(nombreTipo(buscado)).build()));
    }

    private String nombreTipo(String normalizado) {
        for (String tipo : TIPOS_BASE)
            if (FranjasExcel.normalizar(tipo).equals(normalizado)) return tipo;
        return normalizado.substring(0, 1) + normalizado.substring(1).toLowerCase(Locale.ROOT);
    }

    private String normalizar(String valor) {
        return FranjasExcel.normalizar(valor).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private record Ubicacion(String bloque, Integer piso) {}
}
