package subastas.servidor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Divide un script SQL en sentencias separadas por {@code ;}, ignorando los {@code ;} que estén
 * dentro de comentarios ({@code --}, {@code /* *}{@code /}) o de comillas.
 *
 * <p>Se usa para ejecutar el script del modelo ({@code subastas_tiempo_real.sql}) tal como lo
 * entregó el profesor, sentencia por sentencia, con DBComponent.</p>
 */
final class ScriptSql {

    private ScriptSql() {
    }

    /** @return sentencias sin comentarios ni el {@code ;} final */
    static List<String> sentencias(String script) {
        List<String> sentencias = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        int i = 0;
        int n = script.length();
        while (i < n) {
            char c = script.charAt(i);
            char siguiente = i + 1 < n ? script.charAt(i + 1) : '\0';
            if (c == '-' && siguiente == '-') {                 // comentario de línea
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                actual.append('\n');
            } else if (c == '/' && siguiente == '*') {          // comentario de bloque
                int fin = script.indexOf("*/", i + 2);
                i = fin < 0 ? n : fin + 2;
                actual.append(' ');
            } else if (c == '\'' || c == '"') {                 // texto o identificador entre comillas
                int fin = i + 1;
                while (fin < n && script.charAt(fin) != c) {
                    fin++;
                }
                actual.append(script, i, Math.min(fin + 1, n));
                i = fin + 1;
            } else if (c == ';') {
                agregar(sentencias, actual);
                i++;
            } else {
                actual.append(c);
                i++;
            }
        }
        agregar(sentencias, actual);
        return sentencias;
    }

    /** @return {@code true} si la sentencia es {@code CREATE DATABASE} (se ejecuta aparte) */
    static boolean esCreacionDeBase(String sentencia) {
        return sentencia.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").startsWith("CREATE DATABASE ");
    }

    /** Cambia el nombre de la base en {@code CREATE DATABASE nombre ...}. */
    static String conNombreDeBase(String sentencia, String nombre) {
        return sentencia.replaceFirst("(?i)^CREATE\\s+DATABASE\\s+\\S+", "CREATE DATABASE " + nombre);
    }

    private static void agregar(List<String> sentencias, StringBuilder actual) {
        String sentencia = actual.toString().strip();
        if (!sentencia.isEmpty()) {
            sentencias.add(sentencia);
        }
        actual.setLength(0);
    }
}
