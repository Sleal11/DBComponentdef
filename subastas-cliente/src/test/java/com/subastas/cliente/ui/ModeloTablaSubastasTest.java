package com.subastas.cliente.ui;

import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** La tabla del cliente (sin mostrar ventanas). */
class ModeloTablaSubastasTest {

    @Test
    void formateaElTiempoRestante() {
        assertEquals("cerrando…", ModeloTablaSubastas.tiempo(0));
        assertEquals("00:01", ModeloTablaSubastas.tiempo(1));
        assertEquals("04:59", ModeloTablaSubastas.tiempo(299_000));
        assertEquals("1h 05m", ModeloTablaSubastas.tiempo(3_900_000));
        assertEquals("2d 03h", ModeloTablaSubastas.tiempo((2 * 86_400 + 3 * 3600) * 1000L));
    }

    @Test
    void unEventoActualizaLaFilaONuevaArriba() {
        ModeloTablaSubastas m = new ModeloTablaSubastas(() -> 0);
        m.setUsuario("ana");
        m.reemplazar(List.of(resumen(1, 0, null, EstadoSubasta.ABIERTA, null)));
        m.actualizar(resumen(2, 0, null, EstadoSubasta.ABIERTA, null));
        assertEquals(2L, m.getValueAt(0, 0));
        m.actualizar(resumen(1, 3, "ana", EstadoSubasta.CERRADA, "ana"));
        assertEquals(1, m.filaDe(1));
        assertEquals("ana (usted)", m.getValueAt(1, 5));
        assertEquals("Cerrada — ganó ana (usted)", m.getValueAt(1, 7));
        assertEquals("$2.00 (inicial)", m.getValueAt(0, 3));
        assertEquals("16:40", m.getValueAt(0, 6));
    }

    private static ResumenSubasta resumen(long id, int pujas, String mejor, EstadoSubasta estado, String ganador) {
        return new ResumenSubasta(id, "Artículo", "eva", 200, 10, pujas == 0 ? 200 : 900, pujas, mejor, 1_000_000,
                estado, ganador);
    }
}
