package com.dbcomponent.api.exception;

/**
 * Error al conectar, al desconectar o al operar sin conexión activa (gestor no soportado,
 * parámetros incompletos, servidor inaccesible, credenciales inválidas, driver ausente...).
 */
public class ConnectionException extends DBComponentException {

    private static final long serialVersionUID = 1L;

    public ConnectionException(String message) {
        super(message);
    }

    public ConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
