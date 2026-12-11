package subastas.contrato;

import java.util.Map;
import java.util.Objects;

/**
 * Petición del cliente al servidor (una línea JSON por solicitud).
 *
 * @param accion       qué se quiere hacer
 * @param parametros   datos de la acción (las claves están en {@link Parametros})
 * @param idSolicitud  identificador único; el servidor lo devuelve en la {@link Respuesta}
 *                     para que el cliente sepa a qué petición corresponde
 */
public record Solicitud(AccionContrato accion, Map<String, Object> parametros, String idSolicitud) {

    public Solicitud {
        Objects.requireNonNull(accion, "accion");
        parametros = Parametros.copiaInmutable(parametros);
    }
}
