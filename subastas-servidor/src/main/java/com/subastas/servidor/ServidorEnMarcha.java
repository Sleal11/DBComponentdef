package com.subastas.servidor;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.subastas.servidor.negocio.CierreAutomatico;
import com.subastas.servidor.negocio.MotorSubastas;
import com.subastas.servidor.red.ServidorSubastas;

/**
 * Un servidor de subastas funcionando: base de datos conectada, motor, cierre automático y socket
 * abierto. Se obtiene con {@link Arranque#arrancar}.
 */
public final class ServidorEnMarcha implements AutoCloseable {

    private final DBComponent db;
    private final MotorSubastas motor;
    private final CierreAutomatico cierre;
    private final ServidorSubastas servidor;
    private final DatabaseInfo baseDeDatos;

    ServidorEnMarcha(DBComponent db, MotorSubastas motor, CierreAutomatico cierre, ServidorSubastas servidor,
                     DatabaseInfo baseDeDatos) {
        this.db = db;
        this.motor = motor;
        this.cierre = cierre;
        this.servidor = servidor;
        this.baseDeDatos = baseDeDatos;
    }

    /** @return el motor de subastas (para mostrar el estado en la ventana o en las pruebas) */
    public MotorSubastas getMotor() {
        return motor;
    }

    /** @return el servidor TCP */
    public ServidorSubastas getServidor() {
        return servidor;
    }

    /** @return el puerto en el que escucha */
    public int getPuerto() {
        return servidor.getPuerto();
    }

    /** @return gestor de base de datos en uso */
    public DatabaseInfo getBaseDeDatos() {
        return baseDeDatos;
    }

    /** Cierra el socket, detiene el cierre automático y desconecta la base de datos. */
    public void detener() {
        servidor.detener();
        cierre.close();
        db.close();
    }

    @Override
    public void close() {
        detener();
    }
}
