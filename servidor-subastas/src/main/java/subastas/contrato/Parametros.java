package subastas.contrato;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Nombres de los parámetros de las solicitudes y lectura segura de sus valores.
 *
 * <p>El cliente arma el mapa con estas claves y el servidor lo lee con estos métodos, así ambos
 * lados usan exactamente los mismos nombres. Si falta un dato o tiene un tipo incorrecto se lanza
 * {@link IllegalArgumentException} con un mensaje pensado para el usuario.</p>
 */
public final class Parametros {

    public static final String USUARIO = "usuario";
    public static final String CORREO = "correo";
    public static final String CLAVE = "clave";
    public static final String NOMBRE_COMPLETO = "nombreCompleto";
    public static final String MONTO = "monto";
    public static final String MONTO_MAXIMO = "montoMaximo";
    public static final String ID_SUBASTA = "idSubasta";
    public static final String ESTADO = "estado";

    private Parametros() {
    }

    /** Copia que acepta valores {@code null} (a diferencia de {@code Map.copyOf}). */
    public static Map<String, Object> copiaInmutable(Map<String, Object> mapa) {
        if (mapa == null || mapa.isEmpty()) {
            return Map.of();
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(mapa));
    }

    /** @return el texto sin espacios a los lados; error si falta o está vacío */
    public static String texto(Map<String, Object> parametros, String clave) {
        String valor = textoOpcional(parametros, clave);
        if (valor == null) {
            throw new IllegalArgumentException("Falta el dato '" + clave + "'.");
        }
        return valor;
    }

    /** @return el texto sin espacios a los lados, o {@code null} si falta o está vacío */
    public static String textoOpcional(Map<String, Object> parametros, String clave) {
        Object valor = parametros.get(clave);
        if (valor == null) {
            return null;
        }
        String texto = valor.toString().trim();
        return texto.isEmpty() ? null : texto;
    }

    /** @return el valor como número decimal exacto; error si falta o no es un número */
    public static BigDecimal decimal(Map<String, Object> parametros, String clave) {
        BigDecimal valor = decimalOpcional(parametros, clave);
        if (valor == null) {
            throw new IllegalArgumentException("Falta el dato '" + clave + "'.");
        }
        return valor;
    }

    /** @return el valor como número decimal exacto, o {@code null} si falta */
    public static BigDecimal decimalOpcional(Map<String, Object> parametros, String clave) {
        Object valor = parametros.get(clave);
        if (valor == null || valor.toString().isBlank()) {
            return null;
        }
        if (valor instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(valor.toString().trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("El dato '" + clave + "' debe ser un número.");
        }
    }

    /** @return el valor como entero; error si falta o no es un entero */
    public static int entero(Map<String, Object> parametros, String clave) {
        Object valor = parametros.get(clave);
        if (valor == null || valor.toString().isBlank()) {
            throw new IllegalArgumentException("Falta el dato '" + clave + "'.");
        }
        if (valor instanceof Integer numero) {
            return numero;
        }
        try {
            return new BigDecimal(valor.toString().trim()).intValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("El dato '" + clave + "' debe ser un número entero.");
        }
    }
}
