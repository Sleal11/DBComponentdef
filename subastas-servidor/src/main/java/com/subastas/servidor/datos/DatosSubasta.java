package com.subastas.servidor.datos;

import com.subastas.protocolo.modelo.EstadoSubasta;

/**
 * Fila de la tabla {@code subastas} con lo que necesitan las reglas de negocio.
 *
 * @param id               identificador
 * @param vendedorId       vendedor
 * @param descripcion      descripción
 * @param precioInicial    centavos
 * @param incrementoMinimo centavos
 * @param fechaInicio      ms
 * @param fechaCierre      ms
 * @param estado           abierta o cerrada
 */
public record DatosSubasta(long id, long vendedorId, String descripcion, long precioInicial, long incrementoMinimo,
                           long fechaInicio, long fechaCierre, EstadoSubasta estado) {
}
