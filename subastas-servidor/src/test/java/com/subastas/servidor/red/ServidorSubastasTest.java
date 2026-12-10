package com.subastas.servidor.red;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.mensajes.CanalMensajes;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.mensajes.Peticiones;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.Arranque;
import com.subastas.servidor.BasesDePrueba;
import com.subastas.servidor.RelojControlado;
import com.subastas.servidor.ServidorEnMarcha;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Servidor completo (DBComponent + SQLite + sockets + cierre automático) probado desde fuera, con
 * clientes que solo hablan el protocolo JSON por TCP, como lo haría cualquier cliente.
 */
class ServidorSubastasTest {

    private static final long INICIO = 1_700_000_000_000L;
    private static final long ESPERA_MS = 5_000;

    @TempDir
    Path carpeta;

    private final CodecProtocolo codec = new CodecProtocolo();
    private final List<String> sucesos = Collections.synchronizedList(new ArrayList<>());
    private final RelojControlado reloj = new RelojControlado(INICIO);
    private final List<ClienteCrudo> clientes = new ArrayList<>();
    private ServidorEnMarcha servidor;

    @BeforeEach
    void arrancar() throws IOException {
        MonitorServidor monitor = new MonitorServidor() {
            @Override
            public void clienteConectado(String conexion) {
                sucesos.add("conectado");
            }

            @Override
            public void clienteIdentificado(String conexion, String usuario) {
                sucesos.add("identificado " + usuario);
            }

            @Override
            public void clienteDesconectado(String conexion) {
                sucesos.add("desconectado");
            }
        };
        servidor = Arranque.arrancar(BasesDePrueba.sqlite(carpeta), 0, monitor, reloj);
    }

    @AfterEach
    void detener() {
        clientes.forEach(ClienteCrudo::close);
        if (servidor != null) {
            servidor.detener();
        }
    }

    @Test
    void flujoCompletoDeUnaSubastaEntreDosClientes() throws Exception {
        ClienteCrudo vendedor = conectar();
        ClienteCrudo postor = conectar();
        Usuario eva = codec.leer(vendedor.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("eva")), Usuario.class);
        assertEquals("eva", eva.nombre());
        postor.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("ana"));

        // Eva publica una subasta: los dos clientes reciben el aviso.
        ResumenSubasta s = codec.leer(vendedor.pedirOk(Operacion.CREAR_SUBASTA,
                new NuevaSubasta("Bicicleta", "Rodado 26", 50_000, 1_000, 30)), ResumenSubasta.class);
        assertEquals(s, codec.leer(postor.esperarEvento(TipoEvento.SUBASTA_CREADA).datos(), ResumenSubasta.class));
        vendedor.esperarEvento(TipoEvento.SUBASTA_CREADA);

        // Reglas aplicadas a través de la red: el error llega con su código.
        Mensaje propia = vendedor.pedir(Operacion.PUJAR, new Peticiones.Pujar(s.id(), 60_000));
        assertFalse(propia.ok());
        assertEquals(CodigoError.PUJA_PROPIA, propia.error().codigo());
        Mensaje baja = postor.pedir(Operacion.PUJAR, new Peticiones.Pujar(s.id(), 49_999));
        assertEquals(CodigoError.PUJA_INSUFICIENTE, baja.error().codigo());

        // Ana puja: el vendedor se entera al instante.
        postor.pedirOk(Operacion.PUJAR, new Peticiones.Pujar(s.id(), 55_000));
        ResumenSubasta trasPuja = codec.leer(vendedor.esperarEvento(TipoEvento.NUEVA_PUJA).datos(), ResumenSubasta.class);
        assertEquals(55_000, trasPuja.montoActual());
        assertEquals("ana", trasPuja.mejorPostor());

        OfertaMaxima max = codec.leer(vendedor.pedirOk(Operacion.MONTO_MAS_ALTO, new Peticiones.Subasta(s.id())),
                OfertaMaxima.class);
        assertEquals(55_000L, max.monto());
        assertEquals("ana", max.postor());

        // Pasa el tiempo: el cierre automático la cierra y avisa a todos.
        reloj.avanzar(Duration.ofSeconds(30));
        ResumenSubasta cerrada = codec.leer(postor.esperarEvento(TipoEvento.SUBASTA_CERRADA).datos(),
                ResumenSubasta.class);
        assertEquals(EstadoSubasta.CERRADA, cerrada.estado());
        assertEquals("ana", cerrada.ganador());
        ResultadoSubasta ganador = codec.leer(vendedor.pedirOk(Operacion.GANADOR, new Peticiones.Subasta(s.id())),
                ResultadoSubasta.class);
        assertEquals(new ResultadoSubasta(s.id(), EstadoSubasta.CERRADA, "ana", 55_000L), ganador);

        Mensaje tarde = postor.pedir(Operacion.PUJAR, new Peticiones.Pujar(s.id(), 90_000));
        assertEquals(CodigoError.SUBASTA_CERRADA, tarde.error().codigo());
    }

    @Test
    void sinIniciarSesionSoloSePuedeIniciarSesion() throws Exception {
        ClienteCrudo c = conectar();
        assertEquals(CodigoError.NO_IDENTIFICADO, c.pedir(Operacion.LISTAR_SUBASTAS, null).error().codigo());
        assertEquals(CodigoError.NO_IDENTIFICADO,
                c.pedir(Operacion.PUJAR, new Peticiones.Pujar(1, 100)).error().codigo());
        assertEquals(CodigoError.DATOS_INVALIDOS,
                c.pedir(Operacion.INICIAR_SESION, new Peticiones.Sesion("x")).error().codigo());
        c.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("luis"));
        assertTrue(c.pedirOk(Operacion.LISTAR_SUBASTAS, null).isArray());
    }

    @Test
    void unMensajeMalFormadoSeRespondeConErrorYLaConexionSigueViva() throws Exception {
        ClienteCrudo c = conectar();
        c.enviarLinea("esto no es JSON");
        Mensaje r = c.siguienteRespuesta();
        assertFalse(r.ok());
        assertNull(r.id());
        assertEquals(CodigoError.DATOS_INVALIDOS, r.error().codigo());

        c.enviarLinea("{\"id\":5,\"op\":\"INICIAR_SESION\",\"datos\":{\"nombre\":\"ana\"},\"sobra\":1}");
        assertEquals(CodigoError.DATOS_INVALIDOS, c.siguienteRespuesta().error().codigo());

        c.enviarLinea("{\"id\":6,\"op\":\"VOLAR\"}");
        Mensaje desconocida = c.siguienteRespuesta();
        assertEquals(6L, desconocida.id());
        assertEquals(CodigoError.DATOS_INVALIDOS, desconocida.error().codigo());

        c.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("ana"));
    }

    @Test
    void cerrarSesionTerminaLaConexionYElMonitorLoRegistra() throws Exception {
        ClienteCrudo c = conectar();
        c.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("rosa"));
        assertEquals(1, servidor.getServidor().clientesConectados().size());
        assertEquals("rosa @ ", servidor.getServidor().clientesConectados().get(0).substring(0, 7));

        c.pedirOk(Operacion.CERRAR_SESION, null);
        assertTrue(c.esperarCierre(), "El servidor cierra la conexión tras CERRAR_SESION");
        esperarHasta(() -> servidor.getServidor().clientesConectados().isEmpty());
        esperarHasta(() -> sucesos.contains("desconectado"));
        assertEquals(List.of("conectado", "identificado rosa", "desconectado"), sucesos);
    }

    @Test
    void elTextoConAcentosYSimbolosLlegaIntacto() throws Exception {
        ClienteCrudo c = conectar();
        c.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("Begoña"));
        String titulo = "Guitarra «Ñandú» — 100% \"original\" \\ 🎸";
        ResumenSubasta s = codec.leer(c.pedirOk(Operacion.CREAR_SUBASTA,
                new NuevaSubasta(titulo, "línea 1\nlínea 2", 100, 10, 60)), ResumenSubasta.class);
        assertEquals(titulo, s.titulo());
        assertEquals("Begoña", s.vendedor());
        JsonNode detalle = c.pedirOk(Operacion.VER_SUBASTA, new Peticiones.Subasta(s.id()));
        assertEquals("línea 1\nlínea 2", detalle.get("descripcion").asText());
    }

    @Test
    void siElPuertoEstaOcupadoArrancarFallaYNoDejaNadaAbierto() throws IOException {
        try (ServerSocket ocupado = new ServerSocket(0)) {
            Path otra = carpeta.resolve("otra");
            java.nio.file.Files.createDirectories(otra);
            assertThrows(IOException.class,
                    () -> Arranque.arrancar(BasesDePrueba.sqlite(otra), ocupado.getLocalPort(), null, reloj));
        }
    }

    @Test
    void variosClientesPujandoALaVezPorLaRed() throws Exception {
        ClienteCrudo vendedor = conectar();
        vendedor.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("vendedor"));
        ResumenSubasta s = codec.leer(vendedor.pedirOk(Operacion.CREAR_SUBASTA,
                new NuevaSubasta("Cuadro", "", 1_000, 100, 600)), ResumenSubasta.class);
        int n = 6;
        List<ClienteCrudo> postores = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ClienteCrudo p = conectar();
            p.pedirOk(Operacion.INICIAR_SESION, new Peticiones.Sesion("postor" + i));
            postores.add(p);
        }
        List<Thread> hilos = new ArrayList<>();
        AtomicLong aceptadas = new AtomicLong();
        List<Throwable> fallos = Collections.synchronizedList(new ArrayList<>());
        for (ClienteCrudo p : postores) {
            Thread t = new Thread(() -> {
                try {
                    for (int i = 0; i < 10; i++) {
                        JsonNode oferta = p.pedirOk(Operacion.MONTO_MAS_ALTO, new Peticiones.Subasta(s.id()));
                        long monto = oferta.get("monto").isNull() ? 1_000 : oferta.get("monto").asLong() + 100;
                        Mensaje r = p.pedir(Operacion.PUJAR, new Peticiones.Pujar(s.id(), monto));
                        if (r.ok()) {
                            aceptadas.incrementAndGet();
                        } else if (r.error().codigo() != CodigoError.PUJA_INSUFICIENTE
                                && r.error().codigo() != CodigoError.YA_VA_GANANDO) {
                            fallos.add(new AssertionError("Código inesperado: " + r.error()));
                        }
                    }
                } catch (Throwable e) {
                    fallos.add(e);
                }
            });
            hilos.add(t);
            t.start();
        }
        for (Thread t : hilos) {
            t.join(30_000);
        }
        assertEquals(List.of(), fallos);
        JsonNode detalle = vendedor.pedirOk(Operacion.VER_SUBASTA, new Peticiones.Subasta(s.id()));
        assertEquals(aceptadas.get(), detalle.get("pujas").size());
        assertEquals(aceptadas.get(), detalle.get("resumen").get("cantidadPujas").asLong());
        // Cada puja supera a la anterior en el incremento mínimo (vienen de la más reciente a la más antigua).
        JsonNode pujas = detalle.get("pujas");
        for (int i = 0; i + 1 < pujas.size(); i++) {
            assertTrue(pujas.get(i).get("monto").asLong() >= pujas.get(i + 1).get("monto").asLong() + 100);
        }
    }

    // ------------------------------------------------------------------ ayudas

    private ClienteCrudo conectar() throws IOException {
        ClienteCrudo c = new ClienteCrudo(new Socket("localhost", servidor.getPuerto()), codec);
        clientes.add(c);
        return c;
    }

    private static void esperarHasta(java.util.function.BooleanSupplier condicion) throws InterruptedException {
        long limite = System.currentTimeMillis() + ESPERA_MS;
        while (!condicion.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < limite, "La condición no se cumplió a tiempo");
            Thread.sleep(20);
        }
    }

    /**
     * Cliente mínimo que habla el protocolo "a mano": un hilo lee las líneas y separa respuestas y
     * eventos en dos colas.
     */
    private static final class ClienteCrudo implements AutoCloseable {
        private static final Mensaje FIN = Mensaje.fallo(-1L, null);
        private final Socket socket;
        private final CanalMensajes canal;
        private final CodecProtocolo codec;
        private final BlockingQueue<Mensaje> respuestas = new LinkedBlockingQueue<>();
        private final BlockingQueue<Mensaje> eventos = new LinkedBlockingQueue<>();
        private final AtomicLong siguienteId = new AtomicLong(1);

        ClienteCrudo(Socket socket, CodecProtocolo codec) throws IOException {
            this.socket = socket;
            this.canal = new CanalMensajes(socket, codec);
            this.codec = codec;
            Thread lector = new Thread(() -> {
                try {
                    String linea;
                    while ((linea = canal.recibirLinea()) != null) {
                        Mensaje m = codec.decodificar(linea);
                        (m.esEvento() ? eventos : respuestas).add(m);
                    }
                } catch (IOException e) {
                    // conexión cerrada
                }
                respuestas.add(FIN);
            });
            lector.setDaemon(true);
            lector.start();
        }

        synchronized Mensaje pedir(Operacion op, Object datos) throws IOException, InterruptedException {
            long id = siguienteId.getAndIncrement();
            canal.enviar(Mensaje.peticion(id, op, codec.aDatos(datos)));
            Mensaje r = siguienteRespuesta();
            assertEquals(id, r.id(), "Cada respuesta lleva el id de su petición");
            return r;
        }

        JsonNode pedirOk(Operacion op, Object datos) throws IOException, InterruptedException {
            Mensaje r = pedir(op, datos);
            assertTrue(r.ok(), () -> op + " falló: " + r.error());
            return r.datos();
        }

        /** Escribe la línea tal cual en el socket, sin pasar por el codificador. */
        void enviarLinea(String linea) throws IOException {
            var salida = socket.getOutputStream();
            salida.write((linea + "\n").getBytes(StandardCharsets.UTF_8));
            salida.flush();
        }

        Mensaje siguienteRespuesta() throws InterruptedException {
            Mensaje r = respuestas.poll(ESPERA_MS, TimeUnit.MILLISECONDS);
            assertNotNull(r, "El servidor no respondió a tiempo");
            assertFalse(r == FIN, "El servidor cerró la conexión");
            return r;
        }

        Mensaje esperarEvento(TipoEvento tipo) throws InterruptedException {
            long limite = System.currentTimeMillis() + ESPERA_MS;
            while (true) {
                Mensaje e = eventos.poll(Math.max(1, limite - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
                assertNotNull(e, "No llegó el evento " + tipo);
                if (e.evento() == tipo) {
                    return e;
                }
            }
        }

        boolean esperarCierre() throws InterruptedException {
            Mensaje r = respuestas.poll(ESPERA_MS, TimeUnit.MILLISECONDS);
            return r == FIN;
        }

        @Override
        public void close() {
            canal.close();
        }
    }
}
