package com.dbcomponent.gui.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GuiUtilTest {

    @Test
    void parsesParameters() {
        assertArrayEquals(new Object[0], ParameterParser.parse("   "));
        assertArrayEquals(new Object[]{1, "Pérez, Ana", null, new BigDecimal("25.50"), true, "texto", 5_000_000_000L,
                        "it's"},
                ParameterParser.parse("1, 'Pérez, Ana', NULL, 25.50, true, texto, 5000000000, 'it''s'"));
        assertArrayEquals(new Object[]{"null"}, ParameterParser.parse("'null'"), "entre comillas es texto");
        assertThrows(IllegalArgumentException.class, () -> ParameterParser.parse("'sin cerrar"));
    }

    @Test
    void splitsScripts() {
        String script = """
                -- comentario inicial
                INSERT INTO t VALUES ('a;b');
                /* bloque; con punto y coma */ UPDATE t SET x = 1;
                -- solo comentario;
                SELECT 1
                """;
        List<String> statements = SqlScriptSplitter.split(script);
        assertEquals(3, statements.size(), statements.toString());
        assertEquals("-- comentario inicial\nINSERT INTO t VALUES ('a;b')", statements.get(0));
        assertEquals("SELECT 1", statements.get(2).lines().reduce((a, b) -> b).orElseThrow().trim());
    }
}
