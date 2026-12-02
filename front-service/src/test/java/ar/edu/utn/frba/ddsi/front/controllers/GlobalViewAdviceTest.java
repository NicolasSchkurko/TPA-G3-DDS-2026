package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.config.PoliticaDeReclamo;
import ar.edu.utn.frba.ddsi.front.services.EntidadContext;
import ar.edu.utn.frba.ddsi.front.services.NotificacionesUsuarioService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.client.ResourceAccessException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalViewAdviceTest {

    @Test
    void servicioCaidoNoRompeElContadorDeAvisos() {
        NotificacionesUsuarioService notificaciones = mock(NotificacionesUsuarioService.class);
        when(notificaciones.sinLeer(any(), any())).thenThrow(new ResourceAccessException("Connection refused"));
        GlobalViewAdvice advice = new GlobalViewAdvice(
                mock(EntidadContext.class), notificaciones, mock(PoliticaDeReclamo.class));

        long sinLeer = advice.notifNoLeidas(new MockHttpServletRequest(), new MockHttpSession(),
                new UsernamePasswordAuthenticationToken("ana", "x",
                        List.of(new SimpleGrantedAuthority("ROLE_DONANTE"))));

        assertThat(sinLeer).isZero();
    }
}
