package com.subastas.protocolo.modelo;

import java.util.List;

/**
 * Todos los datos de una subasta, con su historial de pujas.
 *
 * @param resumen     datos principales
 * @param descripcion descripción del artículo
 * @param fechaInicio momento de publicación (ms)
 * @param pujas       pujas de la más reciente a la más antigua
 */
public record DetalleSubasta(ResumenSubasta resumen, String descripcion, long fechaInicio, List<Puja> pujas) {

    /** Copia defensiva de la lista. */
    public DetalleSubasta {
        pujas = List.copyOf(pujas);
    }
}
