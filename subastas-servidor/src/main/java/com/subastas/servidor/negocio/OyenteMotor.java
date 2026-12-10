package com.subastas.servidor.negocio;

import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.ResumenSubasta;

/** Recibe los cambios del motor (ya confirmados en la base de datos). */
@FunctionalInterface
public interface OyenteMotor {

    /**
     * @param tipo    qué ocurrió
     * @param subasta estado de la subasta tras el cambio
     */
    void cambio(TipoEvento tipo, ResumenSubasta subasta);
}
