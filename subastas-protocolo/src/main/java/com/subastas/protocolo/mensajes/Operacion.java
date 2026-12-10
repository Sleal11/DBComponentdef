package com.subastas.protocolo.mensajes;

/** Operaciones que el cliente puede pedir al servidor (una por método de {@code ServicioSubastas}). */
public enum Operacion {
    /** Identificarse con un nombre de usuario. Datos: {@link Peticiones.Sesion}. */
    INICIAR_SESION,
    /** Listar todas las subastas. Sin datos. */
    LISTAR_SUBASTAS,
    /** Ver el detalle de una subasta. Datos: {@link Peticiones.Subasta}. */
    VER_SUBASTA,
    /** Publicar una subasta. Datos: {@code NuevaSubasta}. */
    CREAR_SUBASTA,
    /** Pujar. Datos: {@link Peticiones.Pujar}. */
    PUJAR,
    /** Consultar la puja más alta. Datos: {@link Peticiones.Subasta}. */
    MONTO_MAS_ALTO,
    /** Consultar el ganador. Datos: {@link Peticiones.Subasta}. */
    GANADOR,
    /** Consultar cuándo cierra. Datos: {@link Peticiones.Subasta}. */
    CIERRE,
    /** Terminar la sesión. Sin datos. */
    CERRAR_SESION
}
