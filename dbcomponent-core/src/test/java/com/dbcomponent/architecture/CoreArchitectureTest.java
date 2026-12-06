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
 * Verifica automáticamente las reglas de diseño del componente leyendo los {@code import} del
 * código fuente. Si alguien rompe el desacoplamiento, esta prueba falla.
 */
class CoreArchitectureTest {

    private static final Path SOURCES = Path.of("src/main/java/com/dbcomponent");
    private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+)", Pattern.MULTILINE);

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
                Matcher m = IMPORT.matcher(Files.readString(file));
                while (m.find()) {
                    if (forbidden.test(file, m.group(1))) {
                        violations.add(file.getFileName() + " importa " + m.group(1));
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Dependencias no permitidas:\n" + String.join("\n", violations));
    }
}
