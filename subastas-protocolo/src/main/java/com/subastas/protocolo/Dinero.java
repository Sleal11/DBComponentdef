package com.subastas.protocolo;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conversión entre centavos y texto para mostrar o escribir montos. */
public final class Dinero {

    private static final Pattern MONTO = Pattern.compile("\\$?\\s*(\\d{1,12})(?:[.,](\\d{1,2}))?");

    private Dinero() {
    }

    /**
     * @param centavos monto en centavos
     * @return texto como {@code $1,234.50}
     */
    public static String formatear(long centavos) {
        String signo = centavos < 0 ? "-" : "";
        long valor = Math.abs(centavos);
        return signo + String.format(Locale.US, "$%,d.%02d", valor / 100, valor % 100);
    }

    /**
     * Acepta {@code 25}, {@code 25.5}, {@code 25,50} o {@code $25.50} (sin separador de miles).
     *
     * @param texto monto escrito por el usuario
     * @return monto en centavos
     * @throws SubastaException con {@link CodigoError#DATOS_INVALIDOS} si el formato no es válido
     */
    public static long parsear(String texto) {
        Matcher m = MONTO.matcher(texto == null ? "" : texto.trim());
        if (!m.matches()) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS,
                    "Monto no válido: '" + texto + "'. Escriba por ejemplo 25 o 25.50.");
        }
        long enteros = Long.parseLong(m.group(1));
        String dec = m.group(2) == null ? "0" : m.group(2);
        long centavos = dec.length() == 1 ? Long.parseLong(dec) * 10 : Long.parseLong(dec);
        return enteros * 100 + centavos;
    }
}
