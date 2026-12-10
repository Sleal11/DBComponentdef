package com.subastas.servidor.datos;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;
import com.dbcomponent.core.DBComponentFactory;
import com.subastas.servidor.BasesDePrueba;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El esquema creado con las consultas DDL de {@code Queries.json} coincide con {@code Model.yml},
 * comprobado con los metadatos que devuelve DBComponent, en SQLite y en PostgreSQL.
 */
class EsquemaSubastasTest {

    @TempDir
    Path carpeta;

    @Test
    void sqliteCreaElEsquemaYCoincideConElModelo() {
        con(BasesDePrueba.sqlite(carpeta), EsquemaSubastasTest::comprobarEsquema);
    }

    @Test
    void postgresqlCreaElEsquemaYCoincideConElModelo() {
        BasesDePrueba.exigirPostgresql();
        con(BasesDePrueba.postgresql(), EsquemaSubastasTest::comprobarEsquema);
    }

    @Test
    void sqliteDetectaDiferenciasConUnModeloDistinto() {
        con(BasesDePrueba.sqlite(carpeta), EsquemaSubastasTest::comprobarDiferencias);
    }

    @Test
    void postgresqlDetectaDiferenciasConUnModeloDistinto() {
        BasesDePrueba.exigirPostgresql();
        con(BasesDePrueba.postgresql(), EsquemaSubastasTest::comprobarDiferencias);
    }

    private static void comprobarEsquema(DBComponent db) {
        DataModel modelo = EsquemaSubastas.preparar(db);
        // Preparar dos veces no falla ni duplica nada (CREATE ... IF NOT EXISTS).
        EsquemaSubastas.preparar(db);

        assertEquals(List.of("usuarios", "subastas", "pujas"), modelo.tables().stream().map(TableDefinition::name).toList());
        List<String> tablas = db.listTables().stream().map(t -> t.toLowerCase(Locale.ROOT)).toList();
        assertTrue(tablas.containsAll(List.of("usuarios", "subastas", "pujas")), "Tablas: " + tablas);
        assertEquals(List.of(), EsquemaSubastas.verificar(db, modelo));

        var pujas = db.describeTable("pujas");
        assertEquals(List.of("id"), pujas.primaryKeyColumns().stream().map(c -> c.toLowerCase(Locale.ROOT)).toList());
        assertEquals(2, pujas.foreignKeys().size(), "pujas → subastas y pujas → usuarios");
        assertEquals(2, db.describeTable("subastas").foreignKeys().size(), "vendedor y ganador → usuarios");
    }

    private static void comprobarDiferencias(DBComponent db) {
        DataModel real = EsquemaSubastas.preparar(db);
        List<TableDefinition> tablas = new ArrayList<>();
        for (TableDefinition t : real.tables()) {
            if (t.name().equals("pujas")) {
                List<ColumnDefinition> columnas = new ArrayList<>(t.columns());
                columnas.add(new ColumnDefinition("comision", "BIGINT", null, false));
                List<ForeignKeyDefinition> fks = new ArrayList<>(t.foreignKeys());
                fks.add(new ForeignKeyDefinition("monto", "subastas", "id"));
                tablas.add(new TableDefinition(t.name(), columnas, t.primaryKey(), fks));
            } else {
                tablas.add(t);
            }
        }
        tablas.add(new TableDefinition("envios", List.of(new ColumnDefinition("id", "BIGINT", null, false)),
                List.of("id"), List.of()));
        List<String> diferencias = EsquemaSubastas.verificar(db, new DataModel("otro", "9", tablas));

        assertEquals(3, diferencias.size(), "Diferencias: " + diferencias);
        assertTrue(diferencias.contains("pujas: falta la columna comision"), diferencias::toString);
        assertTrue(diferencias.contains("pujas: falta la clave foránea monto → subastas.id"), diferencias::toString);
        assertTrue(diferencias.contains("falta la tabla envios"), diferencias::toString);
    }

    private static void con(ConnectionConfig config, Consumer<DBComponent> prueba) {
        try (DBComponent db = DBComponentFactory.create()) {
            db.connect(config);
            BasesDePrueba.borrarTablas(db);
            try {
                prueba.accept(db);
            } finally {
                BasesDePrueba.borrarTablas(db);
            }
        }
    }
}
