package subastas.contrato;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ProtocoloJsonTest {

    @Test
    void laSolicitudViajaEnUnaSolaLineaYConservaLosDecimales() {
        Map<String, Object> parametros = new HashMap<>();
        parametros.put(Parametros.ID_SUBASTA, "abc");
        parametros.put(Parametros.MONTO, new BigDecimal("150.10"));
        parametros.put(Parametros.ESTADO, null);
        String linea = ProtocoloJson.serializar(new Solicitud(AccionContrato.PUJAR, parametros, "id-1"));

        assertFalse(linea.contains("\n"));
        Solicitud leida = ProtocoloJson.deserializarSolicitud(linea);
        assertEquals(AccionContrato.PUJAR, leida.accion());
        assertEquals("id-1", leida.idSolicitud());
        assertEquals(new BigDecimal("150.10"), Parametros.decimal(leida.parametros(), Parametros.MONTO));
        assertNull(leida.parametros().get(Parametros.ESTADO));
    }

    @Test
    void distingueRespuestasDeEventos() {
        String respuesta = ProtocoloJson.serializar(
                Respuesta.exito("ok", List.of(Map.of("title", "Reloj"))).conIdSolicitud("r1"));
        String evento = ProtocoloJson.serializar(
                new EventoServidor(TipoEvento.NUEVA_PUJA, "ana pujó", Map.of("amount", new BigDecimal("10.00"))));

        Respuesta r = assertInstanceOf(Respuesta.class, ProtocoloJson.deserializarMensaje(respuesta));
        assertTrue(r.ok());
        assertEquals("r1", r.idSolicitud());
        assertEquals("Reloj", r.primeraFila().get("title"));

        EventoServidor e = assertInstanceOf(EventoServidor.class, ProtocoloJson.deserializarMensaje(evento));
        assertEquals(TipoEvento.NUEVA_PUJA, e.tipoEvento());
        assertEquals(new BigDecimal("10.00"), e.datos().get("amount"));
    }

    @Test
    void losDatosDeUnaSubastaSobrevivenElViaje() {
        DatosSubasta datos = new DatosSubasta("Reloj", "Antiguo", 3, "used", new BigDecimal("100.00"), null,
                new BigDecimal("300.00"), new BigDecimal("5.00"), 0, 10, List.of("https://img/1.png"));
        Solicitud ida = new Solicitud(AccionContrato.CREAR_SUBASTA, datos.aParametros(), "x");
        Solicitud vuelta = ProtocoloJson.deserializarSolicitud(ProtocoloJson.serializar(ida));

        assertEquals(datos, DatosSubasta.desdeParametros(vuelta.parametros()));
    }

    @Test
    void rechazaJsonInvalidoYDatosConTipoIncorrecto() {
        assertThrows(IllegalArgumentException.class, () -> ProtocoloJson.deserializarSolicitud("{no es json"));
        assertThrows(IllegalArgumentException.class, () -> ProtocoloJson.deserializarMensaje("[1,2]"));
        assertThrows(IllegalArgumentException.class,
                () -> Parametros.decimal(Map.of(Parametros.MONTO, "diez"), Parametros.MONTO));
        assertThrows(IllegalArgumentException.class, () -> Parametros.texto(Map.of(), Parametros.ID_SUBASTA));
    }
}
