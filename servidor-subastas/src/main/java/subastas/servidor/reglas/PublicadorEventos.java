package subastas.servidor.reglas;

import java.util.UUID;

import subastas.contrato.EventoServidor;

/**
 * Salida de los eventos en tiempo real. Las reglas no saben nada de sockets: solo piden
 * «avisa a todos» o «avisa a este usuario». En el servidor lo implementa {@code BusEventos};
 * en las pruebas, una lista en memoria.
 */
public interface PublicadorEventos {

    /** Envía el evento a todos los clientes conectados. */
    void difundir(EventoServidor evento);

    /** Envía el evento solo a las conexiones donde ese usuario inició sesión. */
    void enviarA(UUID usuario, EventoServidor evento);

    /** Publicador que descarta todo (útil en herramientas y pruebas). */
    PublicadorEventos NINGUNO = new PublicadorEventos() {
        @Override
        public void difundir(EventoServidor evento) {
        }

        @Override
        public void enviarA(UUID usuario, EventoServidor evento) {
        }
    };
}
