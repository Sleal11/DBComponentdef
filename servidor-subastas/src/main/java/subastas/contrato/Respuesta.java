package subastas.contrato;

import java.util.List;
import java.util.Map;

/**
 * Resultado de una solicitud.
 *
 * @param ok          {@code true} si la operación se realizó
 * @param mensaje     texto para mostrar al usuario (éxito o motivo del error)
 * @param datos       filas devueltas (cada fila es un mapa columna → valor)
 * @param idSolicitud el mismo identificador que traía la {@link Solicitud}
 */
public record Respuesta(boolean ok, String mensaje, List<Map<String, Object>> datos, String idSolicitud)
        implements MensajeProtocolo {

    public Respuesta {
        datos = datos == null ? List.of() : List.copyOf(datos);
    }

    public static Respuesta exito(String mensaje, List<Map<String, Object>> datos) {
        return new Respuesta(true, mensaje, datos, null);
    }

    public static Respuesta exito(String mensaje, Map<String, Object> fila) {
        return new Respuesta(true, mensaje, List.of(fila), null);
    }

    public static Respuesta exito(String mensaje) {
        return new Respuesta(true, mensaje, List.of(), null);
    }

    public static Respuesta error(String mensaje) {
        return new Respuesta(false, mensaje, List.of(), null);
    }

    /** @return la misma respuesta marcada con el identificador de la solicitud que contesta */
    public Respuesta conIdSolicitud(String id) {
        return new Respuesta(ok, mensaje, datos, id);
    }

    /** @return la primera fila de datos, o un mapa vacío si no hay datos */
    public Map<String, Object> primeraFila() {
        return datos.isEmpty() ? Map.of() : datos.get(0);
    }
}
