package com.subastas.servidor;

import com.dbcomponent.api.ConnectionConfig;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Lectura de las opciones del modo consola. */
class ServidorAppTest {

    @Test
    void leeOpcionesConValorYBanderas() {
        Map<String, String> op = ServidorApp.opciones(
                new String[]{"--consola", "--puerto", "6000", "--trafico", "--bd", "sqlite"});
        assertEquals(Map.of("--puerto", "6000", "--trafico", "", "--bd", "sqlite"), op);
        assertThrows(IllegalArgumentException.class, () -> ServidorApp.opciones(new String[]{"--consola", "suelto"}));
    }

    @Test
    void construyeLaConfiguracionDeCadaGestor() {
        ConnectionConfig sqlite = ServidorApp.configuracion(Map.of("--archivo", "x.db"));
        assertEquals("sqlite", sqlite.getDatabaseType());
        assertEquals("x.db", sqlite.getDatabase());

        ConnectionConfig pg = ServidorApp.configuracion(Map.of("--bd", "postgresql", "--host", "db",
                "--puerto-bd", "5433", "--base", "subastas", "--usuario", "u", "--clave", "c"));
        assertEquals("postgresql", pg.getDatabaseType());
        assertEquals("db", pg.getHost());
        assertEquals(Integer.valueOf(5433), pg.getPort());
        assertEquals("u", pg.getUsername());

        assertThrows(IllegalArgumentException.class, () -> ServidorApp.configuracion(Map.of("--bd", "oracle")));
    }
}
