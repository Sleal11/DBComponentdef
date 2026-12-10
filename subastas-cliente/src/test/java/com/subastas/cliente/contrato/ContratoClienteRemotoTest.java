package com.subastas.cliente.contrato;

import com.subastas.cliente.red.ClienteSubastas;
import com.subastas.protocolo.ServicioSubastas;

/** El mismo contrato con el cliente remoto: cada llamada viaja como JSON por un socket real. */
class ContratoClienteRemotoTest extends AbstractContratoServicioTest {

    @Override
    protected ServicioSubastas nuevaSesion() {
        return ClienteSubastas.conectar("localhost", servidor.puerto());
    }
}
