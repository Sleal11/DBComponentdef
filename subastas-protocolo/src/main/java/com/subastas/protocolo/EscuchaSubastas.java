package com.subastas.protocolo;

import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.ResumenSubasta;

/**
 * Recibe los avisos que el servidor envía a todos los clientes: subastas creadas, pujas nuevas y
 * subastas cerradas. Así cada cliente ve los cambios en vivo, sin consultar continuamente.
 */
@FunctionalInterface
public interface EscuchaSubastas {

    /**
     * @param tipo    qué ocurrió
     * @param subasta estado de la subasta después del cambio
     */
    void subastaActualizada(TipoEvento tipo, ResumenSubasta subasta);

    /** Se perdió la conexión con el servidor. Por defecto no hace nada. */
    default void conexionPerdida() {
        // Sin acción por defecto.
    }
}
