package com.subastas.servidor.arquitectura;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reglas de dependencias del servidor, comprobadas leyendo su código fuente (como las pruebas de
 * arquitectura de DBComponent). Si alguien salta el componente o mezcla capas, la prueba falla.
 */
class ArquitecturaServidorTest {

    private static final Path FUENTES = Path.of("src/main/java/com/subastas/servidor");

    @Test
    void soloUsaLaApiPublicaDeDBComponentSalvoLaFabricaEnArranque() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> tipo.startsWith("com.dbcomponent.")
                && !tipo.startsWith("com.dbcomponent.api.")
                && !(archivo.endsWith("Arranque.java") && tipo.equals("com.dbcomponent.core.DBComponentFactory")));
    }

    @Test
    void laFabricaDelComponenteSoloApareceEnLaRaizDeComposicion() throws IOException {
        List<String> usan = new ArrayList<>();
        for (Path archivo : archivosJava(FUENTES)) {
            if (codigo(Files.readString(archivo)).contains("DBComponentFactory")) {
                usan.add(archivo.getFileName().toString());
            }
        }
        assertTrue(usan.equals(List.of("Arranque.java")), "Usan DBComponentFactory: " + usan);
    }

    @Test
    void noUsaJdbcNiDriversDirectamente() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> tipo.startsWith("java.sql.") || tipo.startsWith("javax.sql.")
                || tipo.startsWith("org.postgresql") || tipo.startsWith("org.sqlite"));
    }

    @Test
    void elSqlEstaEnQueriesJsonYNoEnElCodigo() throws IOException {
        Pattern sql = Pattern.compile("\"\\s*(SELECT|INSERT|UPDATE|DELETE|CREATE|DROP)\\s", Pattern.CASE_INSENSITIVE);
        List<String> conSql = new ArrayList<>();
        for (Path archivo : archivosJava(FUENTES)) {
            if (sql.matcher(Files.readString(archivo)).find()) {
                conSql.add(archivo.getFileName().toString());
            }
        }
        assertTrue(conSql.isEmpty(), "SQL escrito en el código Java: " + conSql);
    }

    @Test
    void swingSoloEnLaVentanaYEnElPuntoDeEntrada() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> (tipo.startsWith("javax.swing") || tipo.startsWith("java.awt"))
                && !archivo.startsWith(FUENTES.resolve("ui")) && !archivo.endsWith("ServidorApp.java"));
    }

    @Test
    void lasCapasNoSeSaltan() throws IOException {
        // datos y negocio no conocen la red ni la ventana; la red no toca la base de datos.
        BiPredicate<Path, String> redOVentana = (archivo, tipo) -> tipo.startsWith("com.subastas.servidor.red.")
                || tipo.startsWith("com.subastas.servidor.ui.");
        sinReferencias(FUENTES.resolve("datos"), redOVentana);
        sinReferencias(FUENTES.resolve("negocio"), redOVentana);
        sinReferencias(FUENTES.resolve("datos"), (a, t) -> t.startsWith("com.subastas.servidor.negocio."));
        sinReferencias(FUENTES.resolve("red"), (archivo, tipo) -> tipo.startsWith("com.dbcomponent.")
                || tipo.startsWith("com.subastas.servidor.datos.") || tipo.startsWith("com.subastas.servidor.ui."));
        sinReferencias(FUENTES.resolve("ui"), (archivo, tipo) -> tipo.startsWith("com.subastas.servidor.datos."));
    }

    @Test
    void laPruebaDetectaUnaViolacion() {
        // Comprobación de la propia prueba: un import prohibido sí se detecta.
        Set<String> tipos = referencias("import com.dbcomponent.core.DefaultDBComponent;\nclass X { java.sql.Connection c; }");
        assertTrue(tipos.contains("com.dbcomponent.core.DefaultDBComponent"));
        assertTrue(tipos.contains("java.sql.Connection"));
        assertFalse(referencias("// import java.sql.Connection;\nclass X { String s = \"java.sql.Connection\"; }")
                .contains("java.sql.Connection"), "Los comentarios y textos no cuentan");
        assertTrue(referencias("import javax.swing.*;").contains("javax.swing.*"));
    }

    // ------------------------------------------------------------------ ayudas

    private static void sinReferencias(Path raiz, BiPredicate<Path, String> prohibido) throws IOException {
        List<String> violaciones = new ArrayList<>();
        for (Path archivo : archivosJava(raiz)) {
            for (String tipo : referencias(Files.readString(archivo))) {
                if (prohibido.test(archivo, tipo)) {
                    violaciones.add(raiz.relativize(archivo) + " usa " + tipo);
                }
            }
        }
        assertTrue(violaciones.isEmpty(), "Dependencias no permitidas:\n" + String.join("\n", violaciones));
    }

    private static List<Path> archivosJava(Path raiz) throws IOException {
        assertTrue(Files.exists(raiz), "No existe " + raiz.toAbsolutePath());
        try (Stream<Path> s = Files.walk(raiz)) {
            return s.filter(f -> f.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static final Pattern NOMBRE_CALIFICADO =
            Pattern.compile("\\b((?:[a-z_][a-z0-9_]*\\.)+(?:[A-Z][A-Za-z0-9_]*|\\*))");

    /** Tipos con nombre completo (en imports o en el código), sin contar comentarios ni textos. */
    static Set<String> referencias(String fuente) {
        Set<String> encontrados = new LinkedHashSet<>();
        Matcher m = NOMBRE_CALIFICADO.matcher(codigo(fuente));
        while (m.find()) {
            encontrados.add(m.group(1));
        }
        return encontrados;
    }

    /** Quita comentarios y literales de texto. */
    static String codigo(String fuente) {
        StringBuilder out = new StringBuilder(fuente.length());
        int i = 0;
        int n = fuente.length();
        while (i < n) {
            if (fuente.startsWith("//", i)) {
                int fin = fuente.indexOf('\n', i);
                i = fin < 0 ? n : fin;
            } else if (fuente.startsWith("/*", i)) {
                int fin = fuente.indexOf("*/", i + 2);
                i = fin < 0 ? n : fin + 2;
            } else if (fuente.startsWith("\"\"\"", i)) {
                int fin = fuente.indexOf("\"\"\"", i + 3);
                i = fin < 0 ? n : fin + 3;
            } else if (fuente.charAt(i) == '"' || fuente.charAt(i) == '\'') {
                char comilla = fuente.charAt(i);
                i++;
                while (i < n && fuente.charAt(i) != comilla) {
                    i += fuente.charAt(i) == '\\' ? 2 : 1;
                }
                i++;
            } else {
                out.append(fuente.charAt(i));
                i++;
                continue;
            }
            out.append(' ');
        }
        return out.toString();
    }
}
