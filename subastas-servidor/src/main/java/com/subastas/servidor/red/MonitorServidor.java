package com.subastas.servidor.red;

/**
 * Recibe lo que ocurre en el servidor para mostrarlo (ventana o consola). Todos los métodos tienen
 * una implementación vacía; se llaman desde hilos de red, no desde el hilo de la interfaz.
 */
public interface MonitorServidor {

    /** Monitor que no hace nada. */
    MonitorServidor NINGUNO = new MonitorServidor() { };

    /**
     * @param conexion identificador de la conexión ({@code ip:puerto})
     */
    default void clienteConectado(String conexion) {
    }

    /**
     * @param conexion identificador de la conexión
     * @param usuario  nombre con el que inició sesión
     */
    default void clienteIdentificado(String conexion, String usuario) {
    }

    /**
     * @param conexion identificador de la conexión
     */
    default void clienteDesconectado(String conexion) {
    }

    /**
     * @param conexion  identificador de la conexión ({@code *} para un evento enviado a todos)
     * @param entrante  {@code true} si llegó del cliente; {@code false} si se envió
     * @param linea     línea JSON
     */
    default void mensaje(String conexion, boolean entrante, String linea) {
    }

    /**
     * @param texto suceso a registrar
     */
    default void registro(String texto) {
    }
}
