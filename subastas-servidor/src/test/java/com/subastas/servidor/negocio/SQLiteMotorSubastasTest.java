package com.subastas.servidor.negocio;

import com.dbcomponent.api.ConnectionConfig;
import com.subastas.servidor.BasesDePrueba;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/** Reglas de las subastas sobre SQLite (archivo nuevo en cada prueba). */
class SQLiteMotorSubastasTest extends AbstractMotorSubastasTest {

    @TempDir
    Path carpeta;

    @Override
    protected ConnectionConfig config() {
        return BasesDePrueba.sqlite(carpeta);
    }
}
