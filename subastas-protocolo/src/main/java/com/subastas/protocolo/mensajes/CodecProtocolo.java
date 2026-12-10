package com.subastas.protocolo.mensajes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.type.CollectionType;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.SubastaException;

import java.util.List;

/**
 * Convierte mensajes en líneas JSON y al revés, y los datos de los mensajes en objetos Java.
 * Es seguro usarlo desde varios hilos.
 */
public final class CodecProtocolo {

    private final ObjectMapper mapper = new ObjectMapper()
            .disable(SerializationFeature.INDENT_OUTPUT)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    /**
     * @param mensaje mensaje
     * @return el mensaje como una sola línea JSON (sin salto de línea final)
     */
    public String codificar(Mensaje mensaje) {
        try {
            return mapper.writeValueAsString(mensaje);
        } catch (JsonProcessingException e) {
            throw new SubastaException(CodigoError.ERROR_SERVIDOR, "No se pudo codificar el mensaje: " + e.getOriginalMessage(), e);
        }
    }

    /**
     * @param linea línea JSON recibida
     * @return el mensaje
     * @throws SubastaException con {@link CodigoError#DATOS_INVALIDOS} si la línea no es un mensaje válido
     */
    public Mensaje decodificar(String linea) {
        try {
            Mensaje m = mapper.readValue(linea, Mensaje.class);
            int tipos = (m.esPeticion() ? 1 : 0) + (m.esRespuesta() ? 1 : 0) + (m.esEvento() ? 1 : 0);
            if (tipos != 1) {
                throw new SubastaException(CodigoError.DATOS_INVALIDOS,
                        "El mensaje debe ser una petición (op), una respuesta (ok) o un evento (evento).");
            }
            if ((m.esPeticion() || m.esRespuesta()) && m.id() == null && !(m.esRespuesta() && Boolean.FALSE.equals(m.ok()))) {
                throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Falta el número de mensaje (id).");
            }
            return m;
        } catch (JsonProcessingException e) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Mensaje mal formado: " + e.getOriginalMessage(), e);
        }
    }

    /**
     * @param valor objeto (registro, lista...) o {@code null}
     * @return su representación JSON, o {@code null}
     */
    public JsonNode aDatos(Object valor) {
        return valor == null ? null : mapper.valueToTree(valor);
    }

    /**
     * @param datos datos de un mensaje
     * @param tipo  clase esperada
     * @param <T>   tipo esperado
     * @return el objeto
     * @throws SubastaException con {@link CodigoError#DATOS_INVALIDOS} si faltan datos o no encajan
     */
    public <T> T leer(JsonNode datos, Class<T> tipo) {
        if (datos == null || datos.isNull()) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Faltan los datos del mensaje.");
        }
        try {
            return mapper.treeToValue(datos, tipo);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS,
                    "Datos no válidos para " + tipo.getSimpleName() + ": " + mensajeCorto(e), e);
        }
    }

    /**
     * @param datos datos de un mensaje (un arreglo JSON)
     * @param tipo  clase de cada elemento
     * @param <T>   tipo de cada elemento
     * @return la lista
     */
    public <T> List<T> leerLista(JsonNode datos, Class<T> tipo) {
        if (datos == null || !datos.isArray()) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Se esperaba una lista.");
        }
        CollectionType lista = mapper.getTypeFactory().constructCollectionType(List.class, tipo);
        try {
            return mapper.treeToValue(datos, lista);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Lista no válida: " + mensajeCorto(e), e);
        }
    }

    private static String mensajeCorto(Exception e) {
        return e instanceof JsonProcessingException j ? j.getOriginalMessage() : e.getMessage();
    }
}
