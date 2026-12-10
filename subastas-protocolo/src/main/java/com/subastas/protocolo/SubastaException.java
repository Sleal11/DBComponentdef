package com.subastas.protocolo;

import java.util.Objects;

/**
 * Error del simulacro de subastas. Viaja por el socket: el cliente recibe la misma excepción,
 * con el mismo código y mensaje, que lanzó el servidor.
 */
public class SubastaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final CodigoError codigo;

    /**
     * @param codigo  causa del error
     * @param mensaje descripción para el usuario
     */
    public SubastaException(CodigoError codigo, String mensaje) {
        super(mensaje);
        this.codigo = Objects.requireNonNull(codigo, "codigo");
    }

    /**
     * @param codigo  causa del error
     * @param mensaje descripción para el usuario
     * @param causa   excepción original
     */
    public SubastaException(CodigoError codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = Objects.requireNonNull(codigo, "codigo");
    }

    /**
     * @return causa del error
     */
    public CodigoError getCodigo() {
        return codigo;
    }
}
