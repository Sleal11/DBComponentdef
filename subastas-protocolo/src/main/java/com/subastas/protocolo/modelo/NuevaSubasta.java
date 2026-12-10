package com.subastas.protocolo.modelo;

import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.SubastaException;

/**
 * Datos para publicar una subasta.
 *
 * @param titulo           título del artículo (obligatorio, hasta 120 caracteres)
 * @param descripcion      descripción (opcional, hasta 1000 caracteres)
 * @param precioInicial    precio de salida en centavos (mayor que 0)
 * @param incrementoMinimo incremento mínimo entre pujas en centavos (mayor que 0)
 * @param duracionSegundos cuánto dura abierta (de 10 segundos a 30 días)
 */
public record NuevaSubasta(String titulo, String descripcion, long precioInicial, long incrementoMinimo,
                           long duracionSegundos) {

    /** Duración mínima: 10 segundos. */
    public static final long DURACION_MINIMA = 10;
    /** Duración máxima: 30 días. */
    public static final long DURACION_MAXIMA = 30L * 24 * 3600;
    /** Monto máximo admitido: 1.000 millones (en centavos). */
    public static final long MONTO_MAXIMO = 100_000_000_000L;

    /**
     * Comprueba que los datos son válidos.
     *
     * @throws SubastaException con {@link CodigoError#DATOS_INVALIDOS} indicando el problema
     */
    public void validar() {
        if (titulo == null || titulo.isBlank()) {
            throw invalido("El título es obligatorio.");
        }
        if (titulo.strip().length() > 120) {
            throw invalido("El título admite como máximo 120 caracteres.");
        }
        if (descripcion != null && descripcion.length() > 1000) {
            throw invalido("La descripción admite como máximo 1000 caracteres.");
        }
        if (precioInicial <= 0 || precioInicial > MONTO_MAXIMO) {
            throw invalido("El precio inicial debe ser mayor que cero.");
        }
        if (incrementoMinimo <= 0 || incrementoMinimo > MONTO_MAXIMO) {
            throw invalido("El incremento mínimo debe ser mayor que cero.");
        }
        if (duracionSegundos < DURACION_MINIMA || duracionSegundos > DURACION_MAXIMA) {
            throw invalido("La duración debe estar entre 10 segundos y 30 días.");
        }
    }

    private static SubastaException invalido(String mensaje) {
        return new SubastaException(CodigoError.DATOS_INVALIDOS, mensaje);
    }
}
