package com.subastas.protocolo.mensajes;

import com.subastas.protocolo.CodigoError;

/**
 * Error dentro de una respuesta.
 *
 * @param codigo  causa
 * @param mensaje descripción para el usuario
 */
public record ErrorMensaje(CodigoError codigo, String mensaje) {
}
