package com.subastas.protocolo;

/** Causas de error que el servidor comunica al cliente. */
public enum CodigoError {
    /** Se pidió una operación sin haber iniciado sesión. */
    NO_IDENTIFICADO,
    /** Datos que faltan, con formato incorrecto o fuera de rango. */
    DATOS_INVALIDOS,
    /** La subasta pedida no existe. */
    SUBASTA_NO_EXISTE,
    /** La subasta ya cerró: no admite más pujas. */
    SUBASTA_CERRADA,
    /** El monto no alcanza la puja mínima. */
    PUJA_INSUFICIENTE,
    /** El vendedor no puede pujar en su propia subasta. */
    PUJA_PROPIA,
    /** Quien ya tiene la puja más alta no puede superarse a sí mismo. */
    YA_VA_GANANDO,
    /** No hay conexión con el servidor o se perdió. */
    SIN_CONEXION,
    /** Error inesperado en el servidor (por ejemplo, de la base de datos). */
    ERROR_SERVIDOR
}
