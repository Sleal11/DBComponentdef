package com.subastas.protocolo.mensajes;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Un mensaje del protocolo: una línea JSON. Hay tres tipos y cada uno usa unos campos:
 * <ul>
 *   <li><b>Petición</b> (cliente → servidor): {@code id}, {@code op} y opcionalmente {@code datos}.</li>
 *   <li><b>Respuesta</b> (servidor → cliente): {@code id} de la petición, {@code ok} y
 *       {@code datos} o {@code error}.</li>
 *   <li><b>Evento</b> (servidor → todos): {@code evento} y {@code datos}.</li>
 * </ul>
 *
 * @param id     número de la petición (lo elige el cliente; la respuesta lo repite)
 * @param op     operación pedida (texto, para poder responder a operaciones desconocidas)
 * @param datos  datos de la petición, de la respuesta o del evento
 * @param ok     en una respuesta: si la operación tuvo éxito
 * @param error  en una respuesta fallida: el error
 * @param evento en un evento: su tipo
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Mensaje(Long id, String op, JsonNode datos, Boolean ok, ErrorMensaje error, TipoEvento evento) {

    /**
     * @param id    número de la petición
     * @param op    operación
     * @param datos datos (puede ser {@code null})
     * @return petición
     */
    public static Mensaje peticion(long id, Operacion op, JsonNode datos) {
        return new Mensaje(id, op.name(), datos, null, null, null);
    }

    /**
     * @param id    número de la petición respondida
     * @param datos resultado (puede ser {@code null})
     * @return respuesta correcta
     */
    public static Mensaje exito(long id, JsonNode datos) {
        return new Mensaje(id, null, datos, true, null, null);
    }

    /**
     * @param id    número de la petición respondida (puede ser {@code null} si no se pudo leer)
     * @param error error
     * @return respuesta fallida
     */
    public static Mensaje fallo(Long id, ErrorMensaje error) {
        return new Mensaje(id, null, null, false, error, null);
    }

    /**
     * @param tipo  tipo de evento
     * @param datos datos del evento
     * @return evento
     */
    public static Mensaje evento(TipoEvento tipo, JsonNode datos) {
        return new Mensaje(null, null, datos, null, null, tipo);
    }

    /** @return si es una petición */
    public boolean esPeticion() {
        return op != null;
    }

    /** @return si es una respuesta */
    public boolean esRespuesta() {
        return ok != null;
    }

    /** @return si es un evento */
    public boolean esEvento() {
        return evento != null;
    }
}
