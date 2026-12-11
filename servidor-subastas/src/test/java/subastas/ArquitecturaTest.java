package subastas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Reglas de organización del código, comprobadas leyendo los fuentes:
 * el contrato no depende de nadie, el cliente no toca la base de datos y el servidor usa
 * DBComponent solo a través de su API.
 */
class ArquitecturaTest {

    private static final Path FUENTES = Path.of("src", "main", "java", "subastas");

    @Test
    void elContratoNoDependeDelServidorNiDelClienteNiDeLaBase() throws IOException {
        assertTrue(sinImport("contrato", "subastas.servidor", "subastas.cliente", "com.dbcomponent", "javafx"));
    }

    @Test
    void elClienteSoloConoceElContrato() throws IOException {
        assertTrue(sinImport("cliente", "subastas.servidor", "com.dbcomponent", "java.sql"));
    }

    @Test
    void lasReglasNoConocenSocketsNiJavaFX() throws IOException {
        assertTrue(sinImport("servidor/reglas", "java.net", "javafx", "subastas.cliente", "com.dbcomponent.core"));
    }

    @Test
    void soloElInicializadorCreaElComponente() throws IOException {
        List<Path> usanFabrica = archivos("servidor").stream()
                .filter(p -> contiene(p, "DBComponentFactory"))
                .toList();
        assertEquals(List.of(FUENTES.resolve("servidor/InicializadorBD.java")), usanFabrica);
    }

    @Test
    void lasReglasUsanConsultasConNombreYNoSqlSuelto() throws IOException {
        assertTrue(archivos("servidor/reglas").stream()
                .noneMatch(p -> contiene(p, "\"SELECT ") || contiene(p, "\"INSERT ") || contiene(p, "\"UPDATE ")));
    }

    private static boolean sinImport(String paquete, String... prohibidos) throws IOException {
        for (Path archivo : archivos(paquete)) {
            for (String linea : Files.readAllLines(archivo)) {
                for (String prohibido : prohibidos) {
                    if (linea.startsWith("import " + prohibido)) {
                        throw new AssertionError(archivo + " importa " + prohibido);
                    }
                }
            }
        }
        return true;
    }

    private static List<Path> archivos(String paquete) throws IOException {
        try (Stream<Path> recorrido = Files.walk(FUENTES.resolve(paquete))) {
            return recorrido.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static boolean contiene(Path archivo, String texto) {
        try {
            return Files.readString(archivo).contains(texto);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
