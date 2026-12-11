package subastas.contrato;

import java.util.Map;
import java.util.Objects;

/**
 * Mensaje que el servidor envía por iniciativa propia (no contesta a ninguna solicitud).
 *
 * @param tipoEvento qué ocurrió
 * @param mensaje    descripción legible
 * @param datos      detalles (subasta, monto, usuario...)
 */
public record EventoServidor(TipoEvento tipoEvento, String mensaje, Map<String, Object> datos)
        implements MensajeProtocolo {

    public EventoServidor {
        Objects.requireNonNull(tipoEvento, "tipoEvento");
        datos = Parametros.copiaInmutable(datos);
    }
}
