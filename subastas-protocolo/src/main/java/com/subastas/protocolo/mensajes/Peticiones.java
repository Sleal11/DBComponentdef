package com.subastas.protocolo.mensajes;

/** Datos de las peticiones que no tienen un objeto propio en el modelo. */
public final class Peticiones {

    private Peticiones() {
    }

    /**
     * Datos de {@link Operacion#INICIAR_SESION}.
     *
     * @param nombre nombre de usuario
     */
    public record Sesion(String nombre) {
    }

    /**
     * Datos de las operaciones sobre una subasta.
     *
     * @param subastaId subasta
     */
    public record Subasta(long subastaId) {
    }

    /**
     * Datos de {@link Operacion#PUJAR}.
     *
     * @param subastaId subasta
     * @param monto     monto en centavos
     */
    public record Pujar(long subastaId, long monto) {
    }
}
