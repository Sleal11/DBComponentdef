package subastas.servidor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

class ScriptSqlTest {

    @Test
    void divideElScriptDelModeloEnSentencias() throws Exception {
        String script = Files.readString(Path.of("config", InicializadorBD.SCRIPT_MODELO), StandardCharsets.UTF_8);
        List<String> sentencias = ScriptSql.sentencias(script);

        assertEquals(24, sentencias.size(), "1 CREATE DATABASE + 1 extensión + 10 tablas + 12 índices");
        assertTrue(ScriptSql.esCreacionDeBase(sentencias.get(0)));
        assertEquals(10, sentencias.stream().filter(s -> s.startsWith("CREATE TABLE")).count());
        assertEquals(12, sentencias.stream().filter(s -> s.startsWith("CREATE INDEX")).count());
        assertTrue(sentencias.stream().noneMatch(s -> s.contains("--")), "sin comentarios");
    }

    @Test
    void ignoraPuntoYComaDentroDeComentariosYComillas() {
        List<String> sentencias = ScriptSql.sentencias(
                "-- uno; dos\nSELECT 'a;b' AS \"x;y\"; /* c; d */ SELECT 2;\n");
        assertEquals(List.of("SELECT 'a;b' AS \"x;y\"", "SELECT 2"), sentencias);
    }

    @Test
    void cambiaElNombreDeLaBaseEnCreateDatabase() {
        String sentencia = "CREATE DATABASE subastas_tiempo_real\n WITH ENCODING = 'UTF8'";
        assertEquals("CREATE DATABASE otra_bd\n WITH ENCODING = 'UTF8'", ScriptSql.conNombreDeBase(sentencia, "otra_bd"));
        assertFalse(ScriptSql.esCreacionDeBase("CREATE TABLE users (id INT)"));
    }
}
