package com.subastas.servidor;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.core.DBComponentFactory;
import com.subastas.servidor.datos.EsquemaSubastas;
import com.subastas.servidor.negocio.CierreAutomatico;
import com.subastas.servidor.negocio.MotorSubastas;
import com.subastas.servidor.red.MonitorServidor;
import com.subastas.servidor.red.ServidorSubastas;

import java.io.IOException;
import java.time.Clock;

/**
 * Raíz de composición del servidor: el <b>único</b> lugar que crea DBComponent (con su fábrica) y
 * conecta todas las piezas. El resto del servidor solo conoce la API pública del componente.
 */
public final class Arranque {

    /** Cada cuánto se buscan subastas vencidas para cerrarlas. */
    public static final long PERIODO_CIERRE_MS = 250;

    private Arranque() {
    }

    /**
     * Conecta la base de datos, prepara y verifica el esquema, y abre el puerto.
     *
     * @param config  conexión a PostgreSQL o SQLite
     * @param puerto  puerto TCP (0 = uno libre)
     * @param monitor dónde informar de lo que ocurre
     * @param reloj   fuente de la hora
     * @return el servidor funcionando
     * @throws IOException si el puerto está ocupado
     */
    public static ServidorEnMarcha arrancar(ConnectionConfig config, int puerto, MonitorServidor monitor, Clock reloj)
            throws IOException {
        MonitorServidor mon = monitor == null ? MonitorServidor.NINGUNO : monitor;
        DBComponent db = DBComponentFactory.create();
        CierreAutomatico cierre = null;
        try {
            db.connect(config);
            var info = db.getDatabaseInfo();
            mon.registro("Conectado a " + info.productName() + " " + info.productVersion() + ".");
            var modelo = EsquemaSubastas.preparar(db);
            mon.registro("Esquema verificado contra Model.yml (" + modelo.tables().size() + " tablas).");
            MotorSubastas motor = new MotorSubastas(db, reloj);
            cierre = new CierreAutomatico(motor, mon::registro);
            ServidorSubastas servidor = new ServidorSubastas(motor, puerto, mon);
            servidor.iniciar();
            cierre.iniciar(PERIODO_CIERRE_MS);
            return new ServidorEnMarcha(db, motor, cierre, servidor, info);
        } catch (IOException | RuntimeException e) {
            if (cierre != null) {
                cierre.close();
            }
            db.close();
            throw e;
        }
    }
}
