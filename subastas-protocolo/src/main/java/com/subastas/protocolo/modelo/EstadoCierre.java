package com.subastas.protocolo.modelo;

/**
 * Respuesta a «¿cuándo cierra?».
 *
 * @param subastaId    subasta
 * @param fechaCierre  momento de cierre (ms, hora del servidor)
 * @param horaServidor hora del servidor al responder (ms)
 * @param abierta      si todavía admite pujas
 */
public record EstadoCierre(long subastaId, long fechaCierre, long horaServidor, boolean abierta) {

    /**
     * @return milisegundos que faltan para el cierre, según la hora del servidor (0 si ya cerró)
     */
    public long milisegundosRestantes() {
        return Math.max(0, fechaCierre - horaServidor);
    }
}
