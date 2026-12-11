package subastas.servidor.reglas;

/** Valores permitidos por el CHECK de {@code auctions.status} en el script SQL. */
public enum EstadoSubasta {
    DRAFT("draft"),
    SCHEDULED("scheduled"),
    ACTIVE("active"),
    ENDED_NO_BIDS("ended_no_bids"),
    ENDED_RESERVE_NOT_MET("ended_reserve_not_met"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    private final String codigo;

    EstadoSubasta(String codigo) {
        this.codigo = codigo;
    }

    /** @return el texto que se guarda en la columna {@code status} */
    public String codigo() {
        return codigo;
    }

    /** @return {@code true} si la subasta ya no admite cambios */
    public boolean esFinal() {
        return this == ENDED_NO_BIDS || this == ENDED_RESERVE_NOT_MET || this == COMPLETED || this == CANCELLED;
    }

    public static EstadoSubasta desdeCodigo(String codigo) {
        for (EstadoSubasta estado : values()) {
            if (estado.codigo.equals(codigo)) {
                return estado;
            }
        }
        throw new IllegalArgumentException("Estado de subasta desconocido: " + codigo);
    }
}
