package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Conversión de los valores que devuelve DBComponent (UUID, Timestamp, BigDecimal...) y
 * validación de los que llegan del cliente.
 */
public final class Valores {

    /** Mayor valor que cabe en DECIMAL(12, 2). */
    private static final BigDecimal MAXIMO_DECIMAL = new BigDecimal("9999999999.99");

    private Valores() {
    }

    // ------------------------------------------------------------------ Lectura de columnas

    public static UUID uuid(Object valor) {
        if (valor == null) {
            return null;
        }
        return valor instanceof UUID id ? id : UUID.fromString(valor.toString());
    }

    public static BigDecimal decimal(Object valor) {
        if (valor == null) {
            return null;
        }
        BigDecimal numero = valor instanceof BigDecimal d ? d : new BigDecimal(valor.toString());
        return numero.setScale(2, RoundingMode.HALF_UP);
    }

    public static LocalDateTime fecha(Object valor) {
        if (valor == null) {
            return null;
        }
        if (valor instanceof Timestamp marca) {
            return marca.toLocalDateTime();
        }
        if (valor instanceof LocalDateTime fecha) {
            return fecha;
        }
        return LocalDateTime.parse(valor.toString().replace(' ', 'T'));
    }

    public static long entero(Object valor) {
        return valor == null ? 0 : ((Number) valor).longValue();
    }

    // ------------------------------------------------------------------ Conversión a JSON

    /**
     * Convierte un valor de la base de datos en uno que viaja bien en JSON: UUID → texto,
     * fechas → ISO-8601 sin fracciones de segundo; mapas y listas se convierten recursivamente.
     */
    public static Object aJson(Object valor) {
        if (valor instanceof UUID id) {
            return id.toString();
        }
        if (valor instanceof Timestamp || valor instanceof LocalDateTime) {
            return fecha(valor).truncatedTo(ChronoUnit.SECONDS).toString();
        }
        if (valor instanceof BigDecimal numero) {
            return numero.scale() == 2 ? numero : numero.setScale(2, RoundingMode.HALF_UP);
        }
        if (valor instanceof Map<?, ?> mapa) {
            Map<String, Object> copia = new LinkedHashMap<>();
            mapa.forEach((clave, v) -> copia.put(String.valueOf(clave), aJson(v)));
            return copia;
        }
        if (valor instanceof Collection<?> lista) {
            List<Object> copia = new ArrayList<>();
            lista.forEach(v -> copia.add(aJson(v)));
            return copia;
        }
        return valor;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> filaJson(Map<String, Object> fila) {
        return (Map<String, Object>) aJson(fila);
    }

    public static List<Map<String, Object>> filasJson(List<Map<String, Object>> filas) {
        List<Map<String, Object>> copia = new ArrayList<>(filas.size());
        filas.forEach(fila -> copia.add(filaJson(fila)));
        return copia;
    }

    // ------------------------------------------------------------------ Validación de entradas

    /** @return el monto con 2 decimales; error si no es positivo o tiene más de 2 decimales */
    public static BigDecimal montoPositivo(BigDecimal monto, String nombre) {
        if (monto == null) {
            throw new ReglaNegocioException("Indica " + nombre + ".");
        }
        if (monto.signum() <= 0) {
            throw new ReglaNegocioException(capitalizar(nombre) + " debe ser mayor que cero.");
        }
        if (monto.stripTrailingZeros().scale() > 2) {
            throw new ReglaNegocioException(capitalizar(nombre) + " admite como máximo 2 decimales.");
        }
        if (monto.compareTo(MAXIMO_DECIMAL) > 0) {
            throw new ReglaNegocioException(capitalizar(nombre) + " es demasiado grande.");
        }
        return monto.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** @return el texto recortado; error si está vacío o supera el largo permitido */
    public static String texto(String valor, String nombre, int minimo, int maximo) {
        String limpio = valor == null ? "" : valor.trim();
        if (limpio.length() < minimo) {
            throw new ReglaNegocioException(minimo <= 1
                    ? "Indica " + nombre + "."
                    : capitalizar(nombre) + " debe tener al menos " + minimo + " caracteres.");
        }
        if (limpio.length() > maximo) {
            throw new ReglaNegocioException(capitalizar(nombre) + " admite como máximo " + maximo + " caracteres.");
        }
        return limpio;
    }

    /** @return el identificador de subasta; error si no tiene formato UUID */
    public static UUID idSubasta(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new ReglaNegocioException("Indica la subasta.");
        }
        try {
            return UUID.fromString(texto.trim());
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("El identificador de subasta no es válido: " + texto);
        }
    }

    /** @return el monto en formato de moneda: 1234.50 → «$1,234.50» */
    public static String dinero(BigDecimal monto) {
        return String.format(java.util.Locale.US, "$%,.2f", monto);
    }

    private static String capitalizar(String texto) {
        return texto.isEmpty() ? texto : Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
