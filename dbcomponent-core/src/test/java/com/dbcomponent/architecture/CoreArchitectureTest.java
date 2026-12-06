package com.dbcomponent.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifica automáticamente las reglas de diseño del componente analizando el código fuente: los
 * {@code import} y también los nombres completamente calificados escritos sin import (por ejemplo
 * {@code javax.swing.JOptionPane.showMessageDialog(...)}). Si alguien rompe el desacoplamiento,
 * esta prueba falla.
 */
class CoreArchitectureTest {

    private static final Path SOURCES = Path.of("src/main/java/com/dbcomponent");

    /** El componente no depende de ninguna tecnología de interfaz gráfica. */
    @Test
    void coreDoesNotDependOnAnyUserInterface() throws IOException {
        assertNoImports(SOURCES, (file, imp) -> imp.startsWith("javax.swing") || imp.startsWith("java.awt")
                || imp.startsWith("javafx"));
    }

    /** El núcleo solo usa la API estándar java.sql: los drivers se cargan dinámicamente. */
    @Test
    void coreDoesNotDependOnConcreteJdbcDrivers() throws IOException {
        assertNoImports(SOURCES, (file, imp) -> imp.startsWith("org.postgresql") || imp.startsWith("org.sqlite"));
    }

    /** El contrato público no depende de las implementaciones internas ni de JDBC. */
    @Test
    void publicApiDependsOnlyOnItself() throws IOException {
        assertNoImports(SOURCES.resolve("api"), (file, imp) ->
                (imp.startsWith("com.dbcomponent.") && !imp.startsWith("com.dbcomponent.api"))
                        || imp.startsWith("java.sql") || imp.startsWith("com.fasterxml"));
    }

    /** La lectura de archivos (JSON y YAML) está separada de la lógica de conexión. */
    @Test
    void fileReadingIsSeparatedFromDatabaseAccess() throws IOException {
        BiPredicate<Path, String> usesDatabase = (file, imp) -> imp.startsWith("java.sql")
                || imp.startsWith("com.dbcomponent.connection") || imp.startsWith("com.dbcomponent.adapter");
        assertNoImports(SOURCES.resolve("datamodel"), usesDatabase);
        assertNoImports(SOURCES.resolve("query/NamedQueryLoader.java"), usesDatabase);
        assertNoImports(SOURCES.resolve("query/NamedQueryRegistry.java"), usesDatabase);
    }

    /** Solo los adaptadores saben de gestores concretos: el resto no menciona sus clases. */
    @Test
    void onlyAdaptersKnowConcreteDatabases() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (file.startsWith(SOURCES.resolve("adapter"))) {
                    continue;
                }
                String source = Files.readString(file);
                if (source.contains("PostgreSQLAdapter") || source.contains("SQLiteAdapter")) {
                    violations.add(file.getFileName().toString());
                }
            }
        }
        assertTrue(violations.isEmpty(), "Clases fuera de 'adapter' que conocen un gestor concreto: " + violations);
    }

    private static void assertNoImports(Path root, BiPredicate<Path, String> forbidden) throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                for (String type : referencedTypes(Files.readString(file))) {
                    if (forbidden.test(file, type)) {
                        violations.add(file.getFileName() + " usa " + type);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Dependencias no permitidas:\n" + String.join("\n", violations));
    }

    /** Nombres calificados (p. ej. {@code javax.swing.JFrame}) usados en el código, con o sin import. */
    private static final Pattern QUALIFIED_NAME = Pattern.compile("\\b((?:[a-z_][a-z0-9_]*\\.)+[A-Z][A-Za-z0-9_]*)");

    /**
     * Devuelve todas las referencias a tipos de un archivo: los {@code import} y los nombres
     * completamente calificados escritos en el código. Se ignoran comentarios y textos entre
     * comillas, que no son dependencias reales.
     */
    private static List<String> referencedTypes(String source) {
        List<String> found = new ArrayList<>();
        Matcher m = QUALIFIED_NAME.matcher(codeOnly(source));
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }

    /** Sustituye comentarios, textos y caracteres literales por espacios. */
    static String codeOnly(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        int n = source.length();
        while (i < n) {
            if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? n : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                i = end < 0 ? n : end + 3;
            } else if (source.charAt(i) == '"' || source.charAt(i) == '\'') {
                char quote = source.charAt(i);
                i++;
                while (i < n && source.charAt(i) != quote) {
                    i += source.charAt(i) == '\\' ? 2 : 1;
                }
                i++;
            } else {
                out.append(source.charAt(i));
                i++;
                continue;
            }
            out.append(' ');
        }
        return out.toString();
    }
}
