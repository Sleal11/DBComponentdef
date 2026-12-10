package com.subastas.servidor.negocio;

import com.dbcomponent.api.ConnectionConfig;
import com.subastas.servidor.BasesDePrueba;
import org.junit.jupiter.api.BeforeAll;

/** Las mismas reglas sobre PostgreSQL (se omiten si no hay servidor configurado). */
class PostgreSQLMotorSubastasTest extends AbstractMotorSubastasTest {

    @BeforeAll
    static void exigirServidor() {
        BasesDePrueba.exigirPostgresql();
    }

    @Override
    protected ConnectionConfig config() {
        return BasesDePrueba.postgresql();
    }
}
