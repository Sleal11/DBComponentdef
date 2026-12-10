package com.subastas.protocolo;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastas.protocolo.mensajes.CanalMensajes;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.ErrorMensaje;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.mensajes.Peticiones;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResumenSubasta;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProtocoloTest {

    private final CodecProtocolo codec = new CodecProtocolo();

    private static ResumenSubasta resumen() {
        return new ResumenSubasta(3, "Guitarra \"clásica\"\ncon estuche", "ana", 10_000, 500, 12_500, 2, "luis",
                1_800_000_000_000L, EstadoSubasta.ABIERTA, null);
    }

    @Test
    void peticionIdaYVueltaEnUnaSolaLinea() {
        Mensaje m = Mensaje.peticion(7, Operacion.PUJAR, codec.aDatos(new Peticiones.Pujar(3, 2600)));
        String linea = codec.codificar(m);
        assertFalse(linea.contains("\n"));
        assertEquals("{\"id\":7,\"op\":\"PUJAR\",\"datos\":{\"subastaId\":3,\"monto\":2600}}", linea);
        Mensaje leido = codec.decodificar(linea);
        assertTrue(leido.esPeticion());
        assertEquals(new Peticiones.Pujar(3, 2600), codec.leer(leido.datos(), Peticiones.Pujar.class));
    }

    @Test
    void respuestaConDetalleYTextoEspecialConservaLosDatos() {
        DetalleSubasta d = new DetalleSubasta(resumen(), "línea 1\nlínea 2 ñ €", 5,
                List.of(new Puja(2, 3, "luis", 12_500, 9), new Puja(1, 3, "eva", 10_000, 8)));
        String linea = codec.codificar(Mensaje.exito(4, codec.aDatos(d)));
        assertFalse(linea.contains("\n"));
        Mensaje leido = codec.decodificar(linea);
        assertTrue(leido.esRespuesta());
        assertEquals(d, codec.leer(leido.datos(), DetalleSubasta.class));
    }

    @Test
    void errorYEventoSeDistinguen() {
        Mensaje error = codec.decodificar(codec.codificar(
                Mensaje.fallo(9L, new ErrorMensaje(CodigoError.PUJA_INSUFICIENTE, "Muy poco"))));
        assertTrue(error.esRespuesta());
        assertFalse(error.ok());
        assertEquals(CodigoError.PUJA_INSUFICIENTE, error.error().codigo());

        Mensaje evento = codec.decodificar(codec.codificar(Mensaje.evento(TipoEvento.NUEVA_PUJA, codec.aDatos(resumen()))));
        assertTrue(evento.esEvento());
        assertEquals(resumen(), codec.leer(evento.datos(), ResumenSubasta.class));
    }

    @Test
    void listasDeResumenes() {
        JsonNode datos = codec.aDatos(List.of(resumen(), resumen()));
        assertEquals(List.of(resumen(), resumen()), codec.leerLista(datos, ResumenSubasta.class));
    }

    @Test
    void mensajesInvalidosSeRechazanConDatosInvalidos() {
        for (String malo : List.of("no es json", "{}", "{\"op\":\"PUJAR\"}", "{\"id\":1,\"op\":\"X\",\"ok\":true}",
                "{\"id\":1,\"op\":\"PUJAR\",\"desconocido\":1}", "[1,2]")) {
            SubastaException e = assertThrows(SubastaException.class, () -> codec.decodificar(malo), malo);
            assertEquals(CodigoError.DATOS_INVALIDOS, e.getCodigo(), malo);
        }
        JsonNode sinMonto = codec.aDatos(new Peticiones.Subasta(3));
        SubastaException e = assertThrows(SubastaException.class, () -> codec.leer(sinMonto, Peticiones.Pujar.class));
        assertEquals(CodigoError.DATOS_INVALIDOS, e.getCodigo());
        assertThrows(SubastaException.class, () -> codec.leer(null, Peticiones.Pujar.class));
    }

    @Test
    void dineroSeFormateaYSeLee() {
        assertEquals("$1,234.50", Dinero.formatear(123_450));
        assertEquals("$0.05", Dinero.formatear(5));
        assertEquals(2550, Dinero.parsear("25.5"));
        assertEquals(2550, Dinero.parsear("25,50"));
        assertEquals(2500, Dinero.parsear("$25"));
        assertEquals(7, Dinero.parsear("0.07"));
        for (String malo : new String[] {"", "abc", "-5", "1.234,5", "2.555", null}) {
            assertThrows(SubastaException.class, () -> Dinero.parsear(malo), String.valueOf(malo));
        }
    }

    @Test
    void nuevaSubastaValidaSusDatos() {
        new NuevaSubasta("Reloj", null, 100, 50, 60).validar();
        assertThrows(SubastaException.class, () -> new NuevaSubasta(" ", "", 100, 50, 60).validar());
        assertThrows(SubastaException.class, () -> new NuevaSubasta("Reloj", "", 0, 50, 60).validar());
        assertThrows(SubastaException.class, () -> new NuevaSubasta("Reloj", "", 100, 0, 60).validar());
        assertThrows(SubastaException.class, () -> new NuevaSubasta("Reloj", "", 100, 50, 5).validar());
        assertThrows(SubastaException.class, () -> new NuevaSubasta("x".repeat(121), "", 100, 50, 60).validar());
    }

    @Test
    void cierreCalculaElTiempoRestante() {
        assertEquals(4000, new EstadoCierre(1, 10_000, 6_000, true).milisegundosRestantes());
        assertEquals(0, new EstadoCierre(1, 10_000, 12_000, false).milisegundosRestantes());
        assertEquals(13_000, resumen().pujaMinima());
    }

    @Test
    void canalEnviaYRecibePorUnSocketReal() throws Exception {
        try (ServerSocket servidor = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             Socket cliente = new Socket(InetAddress.getLoopbackAddress(), servidor.getLocalPort());
             Socket aceptado = servidor.accept();
             CanalMensajes a = new CanalMensajes(cliente, codec);
             CanalMensajes b = new CanalMensajes(aceptado, codec)) {
            a.enviar(Mensaje.peticion(1, Operacion.LISTAR_SUBASTAS, null));
            a.enviar(Mensaje.peticion(2, Operacion.INICIAR_SESION, codec.aDatos(new Peticiones.Sesion("josé"))));
            assertEquals(Operacion.LISTAR_SUBASTAS.name(), codec.decodificar(b.recibirLinea()).op());
            Mensaje segundo = codec.decodificar(b.recibirLinea());
            assertEquals("josé", codec.leer(segundo.datos(), Peticiones.Sesion.class).nombre());
            a.close();
            assertNull(b.recibirLinea(), "al cerrar el otro extremo se recibe null");
        }
    }

    @Test
    void canalRechazaLineasDemasiadoLargas() throws Exception {
        try (ServerSocket servidor = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
             Socket cliente = new Socket(InetAddress.getLoopbackAddress(), servidor.getLocalPort());
             Socket aceptado = servidor.accept();
             CanalMensajes b = new CanalMensajes(aceptado, codec)) {
            Thread escritor = new Thread(() -> {
                try {
                    OutputStream out = cliente.getOutputStream();
                    out.write("x".repeat(CanalMensajes.MAX_BYTES_LINEA + 10).getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } catch (Exception ignorada) {
                    // el lector puede cerrar antes
                }
            });
            escritor.start();
            assertThrows(java.io.IOException.class, b::recibirLinea);
            escritor.join(5000);
        }
    }
}
