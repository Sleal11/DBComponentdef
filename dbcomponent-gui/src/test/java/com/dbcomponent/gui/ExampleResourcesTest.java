package com.dbcomponent.gui;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.core.DBComponentFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Comprueba que los archivos de ejemplo que incluye la aplicación son válidos y que todas las
 * consultas de Queries.json funcionan (en SQLite, sin necesidad de servidor).
 */
class ExampleResourcesTest {

    @Test
    void exampleModelIsValid() throws IOException {
        try (DBComponent db = DBComponentFactory.create(); InputStream in = getClass().getResourceAsStream("/Model.yml")) {
            DataModel model = db.loadDataModel(in);
            assertEquals(4, model.tables().size());
            assertEquals(List.of("pedido_id", "producto_id"), model.findTable("detalle_pedido").orElseThrow().primaryKey());
        }
    }

    @Test
    void everyExampleQueryRuns(@TempDir Path dir) throws IOException {
        try (DBComponent db = DBComponentFactory.create(); InputStream in = getClass().getResourceAsStream("/Queries.json")) {
            db.loadNamedQueries(in);
            db.connect(ConnectionConfig.builder("sqlite").database(dir.resolve("demo.db").toString()).build());

            db.executeNamed("crearTablaUsuarios");
            db.executeNamed("crearTablaPedidos");
            db.executeNamed("insertarUsuario", 1, "Ana", "ana@correo.com");
            db.executeNamed("insertarUsuario", 2, "Luis", null);
            db.executeNamed("insertarPedido", 10, 1, 25.5);
            assertEquals(2, db.executeNamed("listarUsuarios").getRowCount());
            assertEquals("Ana", db.executeNamed("buscarUsuario", 1).getValue(0, "nombre"));
            assertEquals(1, db.executeNamed("buscarUsuarioPorNombre", "L%").getRowCount());
            assertEquals(1, db.executeNamed("actualizarEmail", "luis@correo.com", 2).updateCount());
            assertEquals(1, db.executeNamed("pedidosPorUsuario", 1).getRowCount());
            assertEquals(2, db.executeNamed("resumenPorUsuario").getRowCount());
            assertEquals(1, db.executeNamed("eliminarUsuario", 2).updateCount());
            assertEquals(1, ((Number) db.executeNamed("contarUsuarios").getValue(0, 0)).intValue());
            db.executeNamed("eliminarTablaPedidos");
            db.executeNamed("eliminarTablaUsuarios");
            assertEquals(List.of(), db.listTables());
            assertEquals(14, db.getNamedQueryNames().size(), "todas las consultas se han probado");
        }
    }
}
