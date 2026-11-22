package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;

class EmailServiceTest {

    @Test
    void verificacionUsaPlantillaComunYEnlaceAlternativo() throws Exception {
        CorreoTransport transport = mock(CorreoTransport.class);
        EnvioCorreoRepository repository = mock(EnvioCorreoRepository.class);
        EmailService service = new EmailService(transport, repository);
        ReflectionTestUtils.setField(service, "appBaseUrl", "http://localhost:8080");

        Usuario usuario = Usuario.builder().id(1).nombre("Ana")
                .correoInstitucional("ana@correounivalle.edu.co").build();
        EnvioCorreo envio = EnvioCorreo.builder().id(5).destinatario(usuario).estado("PENDIENTE").build();
        when(repository.findById(5)).thenReturn(Optional.of(envio));

        service.sendPreparedVerificationEmail(new AccountService.LegacyDispatch(usuario, "token-123", 5));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transport).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();

        assertThat(mensaje.destinatario()).isEqualTo("ana@correounivalle.edu.co");
        assertThat(mensaje.html())
                .contains("Verifica tu cuenta")
                .contains("Información de la cuenta")
                .contains("Verificación")
                .contains("cid:logoUbicateReserva")
                .contains("http://localhost:8080/api/auth/verify?token=token-123")
                .contains("Si el botón no funciona");
        assertThat(mensaje.logoRecurso()).isEqualTo(CorreoUbicatePlantilla.LOGO_RECURSO);
        assertThat(mensaje.logoContentId()).isEqualTo(CorreoUbicatePlantilla.LOGO_CONTENT_ID);
        assertThat(envio.getEstado()).isEqualTo("ENVIADO");
        assertThat(envio.getEnviadoEn()).isNotNull();
    }
}
