package com.subastas.protocolo.modelo;

/**
 * Datos principales de una subasta, tal como se muestran en un listado.
 *
 * @param id               identificador
 * @param titulo           título del artículo
 * @param vendedor         nombre del vendedor
 * @param precioInicial    precio de salida (centavos)
 * @param incrementoMinimo cuánto debe superar cada puja a la anterior (centavos)
 * @param montoActual      puja más alta, o el precio inicial si aún no hay pujas (centavos)
 * @param cantidadPujas    número de pujas recibidas
 * @param mejorPostor      quien tiene la puja más alta, o {@code null}
 * @param fechaCierre      momento de cierre (ms, hora del servidor)
 * @param estado           abierta o cerrada
 * @param ganador          ganador si está cerrada y hubo pujas; si no, {@code null}
 */
public record ResumenSubasta(long id, String titulo, String vendedor, long precioInicial, long incrementoMinimo,
                             long montoActual, int cantidadPujas, String mejorPostor, long fechaCierre,
                             EstadoSubasta estado, String ganador) {

    /**
     * @return el monto mínimo que debe tener la próxima puja (centavos)
     */
    public long pujaMinima() {
        return cantidadPujas == 0 ? precioInicial : montoActual + incrementoMinimo;
    }
}
