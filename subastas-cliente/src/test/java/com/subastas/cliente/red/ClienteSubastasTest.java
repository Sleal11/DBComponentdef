package com.subastas.cliente.red;

import com.subastas.cliente.ServidorDePrueba;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.EscuchaSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lo propio del cliente remoto: eventos, tráfico, conexión perdida y llamadas desde varios hilos. */
class ClienteSubastasTest {

    @TempDir
    Path carpeta;

    private ServidorDePrueba servidor;
    private final List<ClienteSubastas> clientes = new ArrayList<>();

    @BeforeEach
    void arrancar() {
        servidor = new ServidorDePrueba(carpeta);
    }

    @AfterEach
    void detener() {
        clientes.forEach(ClienteSubastas::cerrarSesion);
        servidor.close();
    }

    private ClienteSubastas cliente(String nombre) {
        ClienteSubastas c = ClienteSubastas.conectar("localhost", servidor.puerto());
        clientes.add(c);
        c.iniciarSesion(nombre);
        return c;
    }

    @Test
    void losEventosLleganATodosLosClientesEnOrden() throws Exception {
        ClienteSubastas eva = cliente("eva");
        ClienteSubastas ana = cliente("ana");
        BlockingQueue<String> eventos = new LinkedBlockingQueue<>();
        ana.agregarOyente((tipo, s) -> eventos.add(tipo + " #" + s.id() + " " + s.cantidadPujas() + " "
                + s.estado() + " " + s.ganador()));

        long id = eva.crearSubasta(new NuevaSubasta("Bicicleta", "", 1_000, 100, 20)).id();
        ana.pujar(id, 1_000);
        servidor.avanzar(Duration.ofSeconds(20));

        assertEquals("SUBASTA_CREADA #" + id + " 0 ABIERTA null", siguiente(eventos));
        assertEquals("NUEVA_PUJA #" + id + " 1 ABIERTA null", siguiente(eventos));
        assertEquals("SUBASTA_CERRADA #" + id + " 1 CERRADA ana", siguiente(eventos));
    }

    @Test
    void unOyentePuedeLlamarAlServidorSinBloquearLaLectura() throws Exception {
        ClienteSubastas eva = cliente("eva");
        ClienteSubastas ana = cliente("ana");
        BlockingQueue<Long> montos = new LinkedBlockingQueue<>();
        // Dentro del aviso se hace una petición y se espera su respuesta: si el aviso corriera en el
        // hilo lector, la respuesta nunca se leería (bloqueo).
        ana.agregarOyente((tipo, s) -> {
            if (tipo == TipoEvento.NUEVA_PUJA) {
                montos.add(ana.consultarMontoMasAlto(s.id()).monto());
            }
        });
        long id = ana.crearSubasta(new NuevaSubasta("Silla", "", 500, 50, 60)).id();
        eva.pujar(id, 700);
        Long monto = montos.poll(5, TimeUnit.SECONDS);
        assertEquals(700L, monto);
    }

    @Test
    void elTraficoMuestraCadaLineaEnviadaYRecibida() {
        ClienteSubastas c = ClienteSubastas.conectar("localhost", servidor.puerto());
        clientes.add(c);
        List<String> lineas = Collections.synchronizedList(new ArrayList<>());
        c.agregarOyenteTrafico((enviado, linea) -> lineas.add((enviado ? "> " : "< ") + linea));
        c.iniciarSesion("ana");
        assertEquals(2, lineas.size(), lineas::toString);
        assertTrue(lineas.get(0).startsWith("> {\"id\":1,\"op\":\"INICIAR_SESION\""), lineas.get(0));
        assertTrue(lineas.get(1).startsWith("< {\"id\":1,") && lineas.get(1).contains("\"ok\":true"), lineas.get(1));
    }

    @Test
    void muchasLlamadasSimultaneasDesdeUnMismoClienteRecibenSuPropiaRespuesta() throws Exception {
        ClienteSubastas eva = cliente("eva");
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ids.add(eva.crearSubasta(new NuevaSubasta("Artículo " + i, "", 100 + i, 10, 600)).id());
        }
        ExecutorService hilos = Executors.newFixedThreadPool(8);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            long id = ids.get(i % ids.size());
            resultados.add(hilos.submit(() -> {
                salida.await();
                // Cada respuesta debe corresponder a SU petición (se emparejan por id).
                return eva.verSubasta(id).resumen().id() == id && eva.consultarCierre(id).subastaId() == id;
            }));
        }
        salida.countDown();
        for (Future<Boolean> r : resultados) {
            assertTrue(r.get(20, TimeUnit.SECONDS));
        }
        hilos.shutdown();
    }

    @Test
    void siElServidorSeDetieneSeAvisaYLasLlamadasDanSinConexion() throws Exception {
        ClienteSubastas ana = cliente("ana");
        CountDownLatch perdida = new CountDownLatch(1);
        ana.agregarOyente(new EscuchaSubastas() {
            @Override
            public void subastaActualizada(TipoEvento tipo, ResumenSubasta subasta) {
            }

            @Override
            public void conexionPerdida() {
                perdida.countDown();
            }
        });
        servidor.close();
        assertTrue(perdida.await(5, TimeUnit.SECONDS), "Se avisa de la conexión perdida");
        assertFalse(ana.estaConectado());
        SubastaException e = assertThrows(SubastaException.class, ana::listarSubastas);
        assertEquals(CodigoError.SIN_CONEXION, e.getCodigo());
        ana.cerrarSesion();   // no falla
        servidor = new ServidorDePrueba(java.nio.file.Files.createDirectories(carpeta.resolve("otro")));   // para @AfterEach
    }

    @Test
    void cerrarSesionPorElUsuarioNoAvisaDeConexionPerdida() throws Exception {
        ClienteSubastas ana = cliente("ana");
        CountDownLatch perdida = new CountDownLatch(1);
        ana.agregarOyente(new EscuchaSubastas() {
            @Override
            public void subastaActualizada(TipoEvento tipo, ResumenSubasta subasta) {
            }

            @Override
            public void conexionPerdida() {
                perdida.countDown();
            }
        });
        ana.cerrarSesion();
        assertFalse(perdida.await(500, TimeUnit.MILLISECONDS));
        assertEquals(CodigoError.SIN_CONEXION, assertThrows(SubastaException.class, ana::listarSubastas).getCodigo());
    }

    @Test
    void conectarAUnPuertoSinServidorDaSinConexion() throws IOException {
        int libre;
        try (ServerSocket s = new ServerSocket(0)) {
            libre = s.getLocalPort();
        }
        SubastaException e = assertThrows(SubastaException.class, () -> ClienteSubastas.conectar("localhost", libre));
        assertEquals(CodigoError.SIN_CONEXION, e.getCodigo());
    }

    @Test
    void laSubastaCerradaSeVeIgualDesdeCualquierCliente() throws Exception {
        ClienteSubastas eva = cliente("eva");
        ClienteSubastas ana = cliente("ana");
        long id = eva.crearSubasta(new NuevaSubasta("Libro", "", 100, 10, 10)).id();
        ana.pujar(id, 150);
        servidor.avanzar(Duration.ofSeconds(10));
        long limite = System.currentTimeMillis() + 5_000;
        while (eva.consultarGanador(id).estado() != EstadoSubasta.CERRADA) {
            assertTrue(System.currentTimeMillis() < limite);
            Thread.sleep(50);
        }
        assertEquals(eva.listarSubastas(), ana.listarSubastas());
        assertEquals("ana", ana.verSubasta(id).resumen().ganador());
    }

    private static String siguiente(BlockingQueue<String> cola) throws InterruptedException {
        String e = cola.poll(5, TimeUnit.SECONDS);
        assertNotNull(e, "No llegó el evento");
        return e;
    }
}
