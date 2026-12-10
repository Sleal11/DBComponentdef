package com.subastas.cliente.contrato;

import com.subastas.protocolo.ServicioSubastas;
import com.subastas.servidor.negocio.SesionSubastas;

/** El contrato con la sesión local del servidor (sin red). */
class ContratoSesionLocalTest extends AbstractContratoServicioTest {

    @Override
    protected ServicioSubastas nuevaSesion() {
        return new SesionSubastas(servidor.get().getMotor());
    }
}
