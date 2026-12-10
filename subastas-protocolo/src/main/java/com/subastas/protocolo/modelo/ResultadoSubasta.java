package com.subastas.protocolo.modelo;

/**
 * Respuesta a «¿quién ganó?». Mientras la subasta está abierta no hay ganador.
 *
 * @param subastaId  subasta
 * @param estado     abierta o cerrada
 * @param ganador    ganador, o {@code null} si sigue abierta o nadie pujó
 * @param montoFinal monto ganador en centavos, o {@code null}
 */
public record ResultadoSubasta(long subastaId, EstadoSubasta estado, String ganador, Long montoFinal) {
}
