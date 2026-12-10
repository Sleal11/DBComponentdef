package com.subastas.protocolo.modelo;

/**
 * Puja registrada.
 *
 * @param id        identificador
 * @param subastaId subasta
 * @param postor    nombre de quien pujó
 * @param monto     monto en centavos
 * @param fecha     momento de la puja (ms, hora del servidor)
 */
public record Puja(long id, long subastaId, String postor, long monto, long fecha) {
}
