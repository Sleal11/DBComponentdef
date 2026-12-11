package subastas.contrato;

/**
 * Todo lo que el servidor puede escribir por el socket: o la respuesta a una solicitud o un
 * evento en tiempo real. Al ser {@code sealed}, el compilador garantiza que no hay otro tipo.
 */
public sealed interface MensajeProtocolo permits Respuesta, EventoServidor {
}
