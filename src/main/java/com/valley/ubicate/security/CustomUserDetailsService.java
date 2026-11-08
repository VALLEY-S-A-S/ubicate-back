package com.valley.ubicate.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;

@Service
public class CustomUserDetailsService implements UserDetailsService{

    //@esteban moreno
    //defino en esta clase usuarioRepository para poder acceder a sus metodos
    //en este el de bsuqueda por email
    private final UsuarioRepository usuarioRepository;

    //@esteban moreno 
    //inyeccion de dependecias por constructor para usar misma
    //memoria en toda la clase
    public CustomUserDetailsService(UsuarioRepository usuarioRepository){
        this.usuarioRepository = usuarioRepository;
    }

    //@esteban moreno
    //reescribimos el metodo porque necesitamos entregar
    //otros parametros de busqueda
    //inhabilitar si tenemos un estaod que no sea verificado y
    //traer la contrasenia
    @Override
    public UserDetails loadUserByUsername(String correo) throws UsernameNotFoundException{
        //buscamos por el correo y si no lo encuentra arroja excepcion
        Usuario u = usuarioRepository.findByCorreoInstitucional(correo)
        .orElseThrow(()-> new UsernameNotFoundException("usuario no encontrado: "+correo));
        return desdeUsuario(u);
    }

    // El login y el filtro JWT comparten la misma política sobre la cuenta leída.
    public static UserDetails desdeUsuario(Usuario u) {
        String rol = u.getRol() == null ? null : u.getRol().getNombre();
        return User.builder().username(u.getCorreoInstitucional())
        .password(u.getContraseniaHash())
        .authorities(rol == null ? new String[0] : new String[]{"ROLE_" + rol})
        .disabled(!RolesUsuario.habilitado(u))
        .build();
    }


}
