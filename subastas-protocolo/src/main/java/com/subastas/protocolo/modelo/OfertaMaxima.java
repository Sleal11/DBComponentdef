package com.subastas.protocolo.modelo;

/**
 * Respuesta a «¿cuál es el monto más alto?».
 *
 * @param subastaId     subasta
 * @param monto         puja más alta en centavos, o {@code null} si no hay pujas
 * @param postor        quien la hizo, o {@code null}
 * @param cantidadPujas número de pujas
 * @param precioInicial precio de salida (centavos)
 */
public record OfertaMaxima(long subastaId, Long monto, String postor, int cantidadPujas, long precioInicial) {
}
