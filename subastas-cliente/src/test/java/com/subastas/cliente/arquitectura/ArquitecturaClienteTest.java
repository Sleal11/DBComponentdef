package com.subastas.cliente.arquitectura;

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

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reglas de dependencias del cliente: solo habla el protocolo. No conoce la base de datos, ni
 * DBComponent, ni el código del servidor (aunque las pruebas sí usan un servidor real).
 */
class ArquitecturaClienteTest {

    private static final Path FUENTES = Path.of("src/main/java/com/subastas/cliente");

    @Test
    void noConoceLaBaseDeDatosNiDBComponent() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> tipo.startsWith("com.dbcomponent.") || tipo.startsWith("java.sql.")
                || tipo.startsWith("javax.sql.") || tipo.startsWith("org.postgresql") || tipo.startsWith("org.sqlite"));
    }

    @Test
    void noConoceElCodigoDelServidor() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> tipo.startsWith("com.subastas.servidor."));
    }

    @Test
    void elJarDelClienteNoIncluyeLaBaseDeDatos() throws IOException {
        // En el pom, el servidor (y con él DBComponent y los drivers) es solo una dependencia de prueba.
        String pom = Files.readString(Path.of("pom.xml"));
        int i = pom.indexOf("<artifactId>subastas-servidor</artifactId>");
        assertTrue(i > 0 && pom.indexOf("<scope>test</scope>", i) - i < 120, "subastas-servidor debe ser <scope>test</scope>");
        assertTrue(!pom.contains("<artifactId>dbcomponent-core</artifactId>"), "El cliente no depende de dbcomponent-core");
    }

    @Test
    void swingSoloEnLaVentanaYEnElPuntoDeEntrada() throws IOException {
        sinReferencias(FUENTES, (archivo, tipo) -> (tipo.startsWith("javax.swing") || tipo.startsWith("java.awt"))
                && !archivo.startsWith(FUENTES.resolve("ui")) && !archivo.endsWith("ClienteApp.java"));
    }

    @Test
    void laRedYElSimuladorNoDependenDeLaVentana() throws IOException {
        BiPredicate<Path, String> ventana = (archivo, tipo) -> tipo.startsWith("com.subastas.cliente.ui.");
        sinReferencias(FUENTES.resolve("red"), ventana);
        sinReferencias(FUENTES.resolve("simulacion"), ventana);
        // El simulador solo conoce el contrato, no el cliente de red concreto.
        sinReferencias(FUENTES.resolve("simulacion"), (a, t) -> t.startsWith("com.subastas.cliente.red."));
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
