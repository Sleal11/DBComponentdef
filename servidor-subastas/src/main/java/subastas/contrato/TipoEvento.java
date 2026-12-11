package subastas.contrato;

/** Tipos de evento que el servidor envía sin que nadie los pida (tiempo real). */
public enum TipoEvento {
    /** Se publicó una subasta nueva (a todos). */
    SUBASTA_CREADA,
    /** Una subasta programada llegó a su hora de inicio (a todos). */
    SUBASTA_ACTIVADA,
    /** Alguien pujó, a mano o por puja automática (a todos). */
    NUEVA_PUJA,
    /** Terminó una subasta: por tiempo o por «Comprar ya» (a todos). */
    SUBASTA_CERRADA,
    /** El vendedor canceló su subasta (a todos). */
    SUBASTA_CANCELADA,
    /** Notificación personal guardada en la tabla notifications (solo a su destinatario). */
    NOTIFICACION
}
