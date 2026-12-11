package subastas.contrato;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;

/**
 * Convierte los mensajes del protocolo en JSON y viceversa.
 *
 * <p>Regla del protocolo: <b>un mensaje = una línea</b>. Jackson escribe el JSON sin saltos de
 * línea, así que basta con {@code println} / {@code readLine} en los sockets.</p>
 *
 * <p>Los decimales se leen como {@link java.math.BigDecimal} para no perder centavos.</p>
 */
public final class ProtocoloJson {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            .configure(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES, false);

    private ProtocoloJson() {
    }

    /** @return el mensaje en una sola línea JSON */
    public static String serializar(Object mensaje) {
        try {
            return MAPPER.writeValueAsString(mensaje);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo convertir a JSON: " + e.getOriginalMessage(), e);
        }
    }

    /** Lee una línea enviada por el cliente. */
    public static Solicitud deserializarSolicitud(String linea) {
        try {
            return MAPPER.readValue(linea, Solicitud.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Solicitud JSON inválida: " + e.getOriginalMessage(), e);
        }
    }

    /**
     * Lee una línea enviada por el servidor. Un evento se reconoce porque trae {@code tipoEvento};
     * todo lo demás es una respuesta.
     */
    public static MensajeProtocolo deserializarMensaje(String linea) {
        try {
            JsonNode nodo = MAPPER.readTree(linea);
            if (nodo == null || !nodo.isObject()) {
                throw new IllegalArgumentException("Mensaje JSON inválido: se esperaba un objeto.");
            }
            Class<? extends MensajeProtocolo> tipo = nodo.hasNonNull("tipoEvento")
                    ? EventoServidor.class
                    : Respuesta.class;
            return MAPPER.treeToValue(nodo, tipo);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Mensaje JSON inválido: " + e.getOriginalMessage(), e);
        }
    }
}
