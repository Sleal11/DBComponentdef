package com.subastas.protocolo.modelo;

/**
 * Usuario del sistema (vendedor o postor).
 *
 * @param id     identificador
 * @param nombre nombre de usuario
 */
public record Usuario(long id, String nombre) {
}
