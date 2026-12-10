package com.subastas.protocolo.mensajes;

/** Avisos que el servidor envía a todos los clientes conectados. */
public enum TipoEvento {
    /** Se publicó una subasta. */
    SUBASTA_CREADA,
    /** Una subasta recibió una puja. */
    NUEVA_PUJA,
    /** Una subasta llegó a su hora de cierre. */
    SUBASTA_CERRADA
}
