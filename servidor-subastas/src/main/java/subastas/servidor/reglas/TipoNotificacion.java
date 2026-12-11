package subastas.servidor.reglas;

/** Valores permitidos por el CHECK de {@code notifications.type} en el script SQL. */
public enum TipoNotificacion {
    /** Otra persona superó tu puja. */
    OUTBID("outbid"),
    /** Ganaste la subasta. */
    WON("won"),
    /** Una subasta que sigues o en la que pujaste está por terminar. */
    ENDING_SOON("ending_soon"),
    /** Terminó (o se canceló) una subasta en la que participabas. */
    AUCTION_CLOSED("auction_closed"),
    /** Se registró un pago tuyo o de tu subasta. */
    PAYMENT_UPDATE("payment_update"),
    /** Mensajes generales (bienvenida, recargas). */
    SYSTEM("system");

    private final String codigo;

    TipoNotificacion(String codigo) {
        this.codigo = codigo;
    }

    /** @return el texto que se guarda en la columna {@code type} */
    public String codigo() {
        return codigo;
    }
}
