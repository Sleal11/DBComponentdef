package com.subastas.protocolo.modelo;

/** Estado de una subasta. */
public enum EstadoSubasta {
    /** Admite pujas hasta su fecha de cierre. */
    ABIERTA,
    /** Ya cerró: tiene ganador (o ninguno, si nadie pujó) y no admite pujas. */
    CERRADA
}
