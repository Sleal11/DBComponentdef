package com.dbcomponent.datamodel;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;
import com.dbcomponent.core.DBComponentFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Carga e interpretación de Model.yml (no necesita base de datos).
 */
class DataModelLoaderTest {

    private final DataModelLoader loader = new DataModelLoader();

    private static InputStream yaml(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private DataModelException invalid(String text) {
        return assertThrows(DataModelException.class, () -> loader.load(yaml(text)));
    }

    @Test
    void interpretsValidModel() throws IOException {
        DataModel model;
        try (InputStream in = getClass().getResourceAsStream("/Model.yml")) {
            model = loader.load(in);
        }
        assertEquals("tienda", model.name());
        assertEquals("1.0", model.version());
        assertEquals(List.of("usuarios", "pedidos"), model.tables().stream().map(TableDefinition::name).toList());

        TableDefinition usuarios = model.findTable("usuarios").orElseThrow();
        assertEquals(List.of("id"), usuarios.primaryKey());
        ColumnDefinition nombre = usuarios.findColumn("nombre").orElseThrow();
        assertEquals("VARCHAR(100)", nombre.fullType());
        assertFalse(nombre.nullable());
        assertTrue(usuarios.findColumn("email").orElseThrow().nullable(), "nullable por defecto");
        assertNull(usuarios.findColumn("id").orElseThrow().length());

        TableDefinition pedidos = model.findTable("pedidos").orElseThrow();
        assertEquals(List.of("id"), pedidos.primaryKey(), "admite un valor simple como lista");
        assertEquals(List.of(new ForeignKeyDefinition("usuario_id", "usuarios", "id")), pedidos.foreignKeys());
    }

    @Test
    void loadsThroughTheComponentWithoutConnection(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("Model.yml");
        try (InputStream in = getClass().getResourceAsStream("/Model.yml")) {
            Files.copy(in, file);
        }
        try (DBComponent db = DBComponentFactory.create()) {
            assertEquals(2, db.loadDataModel(file).tables().size());
            assertFalse(db.isConnected(), "cargar el modelo no requiere conexión");
        }
    }

    @Test
    void reportsAllValidationErrorsTogether() {
        DataModelException e = invalid("""
                tables:
                  - name: a
                    columns:
                      - { name: id, type: INTEGER }
                      - { name: id, type: TEXT }
                      - { name: x, length: -1 }
                    primaryKey: [nada]
                    foreignKeys:
                      - column: x
                        references: { table: b, column: id }
                      - column: id
                        references: { table: a, column: zz }
                      - column: fantasma
                  - name: A
                    columns: []
                """);
        List<String> errors = e.getErrors();
        assertTrue(errors.contains("falta el nombre del modelo ('name')"), errors.toString());
        assertTrue(errors.contains("tabla 'a', columna 'id': el nombre está repetido"), errors.toString());
        assertTrue(errors.contains("tabla 'a', columna 'x': falta el tipo ('type')"), errors.toString());
        assertTrue(errors.contains("tabla 'a', columna 'x': la longitud debe ser positiva"), errors.toString());
        assertTrue(errors.contains("tabla 'a': la clave primaria usa la columna inexistente 'nada'"), errors.toString());
        assertTrue(errors.contains("tabla 'a': la clave foránea 'x' referencia la tabla inexistente 'b'"), errors.toString());
        assertTrue(errors.contains("tabla 'a': la clave foránea 'id' referencia la columna inexistente 'a.zz'"),
                errors.toString());
        assertTrue(errors.contains("tabla 'a': la clave foránea usa la columna inexistente 'fantasma'"), errors.toString());
        assertTrue(errors.contains("tabla 'A': el nombre está repetido"), errors.toString());
        assertTrue(errors.contains("tabla 'A': debe tener al menos una columna"), errors.toString());
        assertEquals(11, errors.size(), errors.toString());
    }

    @Test
    void modelNeedsTables() {
        assertEquals(List.of("el modelo debe declarar al menos una tabla ('tables')"), invalid("name: vacio").getErrors());
    }

    @Test
    void detectsTyposInPropertyNames() {
        DataModelException e = invalid("""
                name: m
                tables:
                  - name: t
                    columns:
                      - { name: id, type: INTEGER, nulable: false }
                """);
        String error = e.getErrors().get(0);
        assertTrue(error.contains("propiedad desconocida 'nulable'"), error);
        assertTrue(error.contains("tables[0].columns[0]"), error);
    }

    @Test
    void detectsWrongValueTypes() {
        DataModelException e = invalid("""
                name: m
                tables:
                  - name: t
                    columns:
                      - { name: id, type: INTEGER, length: muchos }
                """);
        assertTrue(e.getErrors().get(0).contains("formato incorrecto"), e.getErrors().toString());
    }

    @Test
    void malformedYamlFails() {
        DataModelException e = invalid("name: m\ntables: [\n  - a: b: c");
        assertTrue(e.getMessage().contains("YAML mal formado"), e.getMessage());
    }

    @Test
    void emptyOrMissingFileFails(@TempDir Path dir) {
        assertEquals(List.of("el archivo está vacío"), invalid("").getErrors());
        DataModelException e = assertThrows(DataModelException.class, () -> loader.load(dir.resolve("no.yml")));
        assertTrue(e.getMessage().contains("No existe"));
    }
}
