package com.dbcomponent.query;

import com.dbcomponent.api.exception.NamedQueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lectura y validación de Queries.json (sin base de datos).
 */
class NamedQueryLoaderTest {

    private final NamedQueryLoader loader = new NamedQueryLoader();

    private static InputStream json(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void loadsQueriesInFileOrder() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/Queries.json")) {
            Map<String, String> queries = loader.load(in);
            assertEquals(List.of("listarUsuarios", "buscarUsuario", "insertarUsuario", "contarUsuarios",
                    "eliminarUsuario"), List.copyOf(queries.keySet()));
            assertEquals("SELECT id, nombre, email FROM usuarios WHERE id = ?", queries.get("buscarUsuario"));
        }
    }

    @Test
    void loadsFromPath(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("Queries.json");
        Files.writeString(file, "{\"q\": \"SELECT 1\"}");
        assertEquals(Map.of("q", "SELECT 1"), loader.load(file));
    }

    @Test
    void missingFileFails(@TempDir Path dir) {
        NamedQueryException e = assertThrows(NamedQueryException.class, () -> loader.load(dir.resolve("nada.json")));
        assertTrue(e.getMessage().contains("No existe"));
    }

    @Test
    void malformedJsonFails() {
        NamedQueryException e = assertThrows(NamedQueryException.class, () -> loader.load(json("{\"a\": ")));
        assertTrue(e.getMessage().contains("mal formado"));
    }

    @Test
    void rootMustBeObject() {
        assertThrows(NamedQueryException.class, () -> loader.load(json("[\"SELECT 1\"]")));
        assertThrows(NamedQueryException.class, () -> loader.load(json("")));
    }

    @Test
    void valuesMustBeNonEmptyText() {
        NamedQueryException e = assertThrows(NamedQueryException.class,
                () -> loader.load(json("{\"a\": 5, \"b\": \"  \", \"c\": \"SELECT 1\"}")));
        assertTrue(e.getMessage().contains("'a' debe ser un texto SQL"));
        assertTrue(e.getMessage().contains("'b' está vacía"));
    }

    @Test
    void duplicateNamesFail() {
        NamedQueryException e = assertThrows(NamedQueryException.class,
                () -> loader.load(json("{\"a\": \"SELECT 1\", \"a\": \"SELECT 2\"}")));
        assertTrue(e.getMessage().toLowerCase().contains("duplicate"), e.getMessage());
    }

    @Test
    void registryReportsMissingQueries() {
        NamedQueryRegistry registry = new NamedQueryRegistry();
        NamedQueryException e = assertThrows(NamedQueryException.class, () -> registry.getSql("x"));
        assertTrue(e.getMessage().contains("No se ha cargado"));
        registry.replaceAll(Map.of("a", "SELECT ?"));
        e = assertThrows(NamedQueryException.class, () -> registry.getSql("x"));
        assertTrue(e.getMessage().contains("'x'"));
        assertEquals(1, registry.getParameterCount("a"));
    }

    @Test
    void placeholderCounterIgnoresLiteralsAndComments() {
        assertEquals(0, PlaceholderCounter.count("SELECT 1"));
        assertEquals(2, PlaceholderCounter.count("SELECT * FROM t WHERE a = ? AND b = ?"));
        assertEquals(1, PlaceholderCounter.count("SELECT '¿?' , \"col?\" FROM t WHERE a = ? -- ¿y esto?\n"));
        assertEquals(1, PlaceholderCounter.count("SELECT /* ? */ ? FROM t"));
        assertEquals(1, PlaceholderCounter.count("SELECT 'it''s ?' , ?"));
    }
}
