package com.subastas.servidor.datos;

/**
 * La puja más alta de una subasta.
 *
 * @param usuarioId quien la hizo
 * @param postor    su nombre
 * @param monto     centavos
 */
public record MejorPuja(long usuarioId, String postor, long monto) {
}
