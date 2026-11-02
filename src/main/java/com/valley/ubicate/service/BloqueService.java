package com.valley.ubicate.service;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.BloqueAdminResponse;
import com.valley.ubicate.dto.BloqueRequest;
import com.valley.ubicate.exception.AdminSinSedeException;
import com.valley.ubicate.exception.BloqueDuplicadoException;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@Service
public class BloqueService {

    private final BloqueRepository bloqueRepository;
    private final UsuarioRepository usuarioRepository;

    public BloqueService(BloqueRepository bloqueRepository, UsuarioRepository usuarioRepository) {
        this.bloqueRepository = bloqueRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public List<BloqueAdminResponse> listar(String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        return bloqueRepository.findBySedeIdOrderByNombreAsc(sede.getId()).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public BloqueAdminResponse crear(BloqueRequest request, String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        String nombre = request.getNombre().trim();
        String nombreNormalizado = normalizar(nombre);

        if (bloqueRepository.existsBySedeIdAndNombreNormalizado(sede.getId(), nombreNormalizado)) {
            throw new BloqueDuplicadoException();
        }

        Bloque bloque = Bloque.builder()
                .sede(sede)
                .nombre(nombre)
                .nombreNormalizado(nombreNormalizado)
                .pisos(request.getPisos())
                .build();

        try {
            bloque = bloqueRepository.saveAndFlush(bloque);
        } catch (DataIntegrityViolationException e) {
            throw new BloqueDuplicadoException();
        }

        return toDto(bloque);
    }

    private Sede resolverSedeAdmin(String correoAdmin) {
        Usuario admin = usuarioRepository.findByCorreoInstitucional(correoAdmin)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario administrador no encontrado"));

        if (admin.getSede() == null) {
            throw new AdminSinSedeException();
        }

        return admin.getSede();
    }

    private String normalizar(String nombre) {
        return nombre.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private BloqueAdminResponse toDto(Bloque bloque) {
        return BloqueAdminResponse.builder()
                .id(bloque.getId())
                .nombre(bloque.getNombre())
                .pisos(bloque.getPisos())
                .build();
    }
}
