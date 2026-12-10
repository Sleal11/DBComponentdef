package com.subastas.servidor.negocio;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.core.DBComponentFactory;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.BasesDePrueba;
import com.subastas.servidor.RelojControlado;
import com.subastas.servidor.datos.EsquemaSubastas;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reglas del simulacro de subastas. Las mismas pruebas se ejecutan sobre SQLite y PostgreSQL
 * (subclases), lo que demuestra que el servidor no depende del gestor gracias a DBComponent.
 */
abstract class AbstractMotorSubastasTest {

    /** 14/11/2023 22:13:20 UTC: hora fija para que las pruebas sean repetibles. */
    private static final long INICIO = 1_700_000_000_000L;

    protected DBComponent db;
    protected RelojControlado reloj;
    protected MotorSubastas motor;

    /** @return la base de datos sobre la que se prueba */
    protected abstract ConnectionConfig config();

    @BeforeEach
    void abrir() {
        db = DBComponentFactory.create();
        db.connect(config());
        BasesDePrueba.borrarTablas(db);
        EsquemaSubastas.preparar(db);
        reloj = new RelojControlado(INICIO);
        motor = new MotorSubastas(db, reloj);
    }

    @AfterEach
    void cerrar() {
        if (db != null) {
            BasesDePrueba.borrarTablas(db);
            db.close();
        }
    }

    // ------------------------------------------------------------------ usuarios

    @Test
    void iniciarSesionCreaElUsuarioUnaVezYLuegoLoReutiliza() {
        Usuario ana = motor.iniciarSesion("ana");
        Usuario otraVez = motor.iniciarSesion("  ana  ");
        Usuario luis = motor.iniciarSesion("luis_2");
        assertEquals(ana, otraVez);
        assertEquals("ana", ana.nombre());
        assertTrue(luis.id() != ana.id());
    }

    @Test
    void rechazaNombresDeUsuarioNoValidos() {
        for (String nombre : new String[]{null, "", "ab", "con espacio", "x".repeat(31), "a;DROP"}) {
            assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.iniciarSesion(nombre));
        }
    }

    // ------------------------------------------------------------------ crear y consultar

    @Test
    void crearSubastaGuardaLosDatosYCalculaLaHoraDeCierre() {
        Usuario vendedor = motor.iniciarSesion("vendedor");
        ResumenSubasta s = motor.crear(vendedor, nueva(10_000, 500, 60));

        assertEquals("Reloj antiguo", s.titulo());
        assertEquals("vendedor", s.vendedor());
        assertEquals(10_000, s.precioInicial());
        assertEquals(500, s.incrementoMinimo());
        assertEquals(10_000, s.montoActual());
        assertEquals(0, s.cantidadPujas());
        assertEquals(INICIO + 60_000, s.fechaCierre());
        assertEquals(EstadoSubasta.ABIERTA, s.estado());
        assertNull(s.mejorPostor());
        assertNull(s.ganador());
        assertEquals(10_000, s.pujaMinima());

        DetalleSubasta d = motor.detalle(s.id());
        assertEquals("Con cadena, funciona", d.descripcion());
        assertEquals(INICIO, d.fechaInicio());
        assertTrue(d.pujas().isEmpty());
        assertEquals(List.of(s), motor.listar());
    }

    @Test
    void rechazaSubastasConDatosNoValidos() {
        Usuario v = motor.iniciarSesion("vendedor");
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.crear(v, null));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.crear(v, new NuevaSubasta(" ", "", 100, 10, 60)));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.crear(v, new NuevaSubasta("x", "", 0, 10, 60)));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.crear(v, new NuevaSubasta("x", "", 100, 0, 60)));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.crear(v, new NuevaSubasta("x", "", 100, 10, 1)));
        assertTrue(motor.listar().isEmpty(), "No debe quedar ninguna subasta a medias");
    }

    @Test
    void listarDevuelveLasMasRecientesPrimero() {
        Usuario v = motor.iniciarSesion("vendedor");
        long a = motor.crear(v, nueva(100, 10, 60)).id();
        long b = motor.crear(v, nueva(200, 10, 60)).id();
        assertEquals(List.of(b, a), motor.listar().stream().map(ResumenSubasta::id).toList());
    }

    @Test
    void consultarUnaSubastaQueNoExisteDaSubastaNoExiste() {
        Usuario u = motor.iniciarSesion("alguien");
        for (Executable op : List.<Executable>of(() -> motor.detalle(99), () -> motor.montoMasAlto(99),
                () -> motor.ganador(99), () -> motor.cierre(99), () -> motor.pujar(u, 99, 1_000))) {
            assertCodigo(CodigoError.SUBASTA_NO_EXISTE, op);
        }
    }

    // ------------------------------------------------------------------ pujas

    @Test
    void laPrimeraPujaDebeAlcanzarElPrecioInicial() {
        long id = subasta(10_000, 500, 60);
        Usuario ana = motor.iniciarSesion("ana");
        assertCodigo(CodigoError.PUJA_INSUFICIENTE, () -> motor.pujar(ana, id, 9_999));
        Puja p = motor.pujar(ana, id, 10_000);
        assertEquals(10_000, p.monto());
        assertEquals("ana", p.postor());
        assertEquals(id, p.subastaId());
        assertEquals(INICIO, p.fecha());
    }

    @Test
    void lasPujasSiguientesDebenSuperarLaMaximaEnElIncrementoMinimo() {
        long id = subasta(10_000, 500, 60);
        Usuario ana = motor.iniciarSesion("ana");
        Usuario luis = motor.iniciarSesion("luis");
        motor.pujar(ana, id, 10_000);
        assertCodigo(CodigoError.PUJA_INSUFICIENTE, () -> motor.pujar(luis, id, 10_499));
        motor.pujar(luis, id, 10_500);
        motor.pujar(ana, id, 20_000);

        ResumenSubasta r = motor.listar().get(0);
        assertEquals(20_000, r.montoActual());
        assertEquals(3, r.cantidadPujas());
        assertEquals("ana", r.mejorPostor());
        assertEquals(20_500, r.pujaMinima());
    }

    @Test
    void elVendedorNoPuedePujarEnSuPropiaSubasta() {
        Usuario v = motor.iniciarSesion("vendedor");
        long id = motor.crear(v, nueva(100, 10, 60)).id();
        assertCodigo(CodigoError.PUJA_PROPIA, () -> motor.pujar(v, id, 1_000));
    }

    @Test
    void quienVaGanandoNoPuedeSubirseASiMismo() {
        long id = subasta(100, 10, 60);
        Usuario ana = motor.iniciarSesion("ana");
        motor.pujar(ana, id, 100);
        assertCodigo(CodigoError.YA_VA_GANANDO, () -> motor.pujar(ana, id, 500));
    }

    @Test
    void rechazaMontosNoValidos() {
        long id = subasta(100, 10, 60);
        Usuario ana = motor.iniciarSesion("ana");
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.pujar(ana, id, 0));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.pujar(ana, id, -500));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> motor.pujar(ana, id, NuevaSubasta.MONTO_MAXIMO + 1));
    }

    @Test
    void elDetalleMuestraTodasLasPujasDeLaMasRecienteALaMasAntigua() {
        long id = subasta(100, 10, 60);
        Usuario ana = motor.iniciarSesion("ana");
        Usuario luis = motor.iniciarSesion("luis");
        motor.pujar(ana, id, 100);
        reloj.avanzar(Duration.ofSeconds(1));
        motor.pujar(luis, id, 150);
        reloj.avanzar(Duration.ofSeconds(1));
        motor.pujar(ana, id, 400);

        List<Puja> pujas = motor.detalle(id).pujas();
        assertEquals(List.of(400L, 150L, 100L), pujas.stream().map(Puja::monto).toList());
        assertEquals(List.of("ana", "luis", "ana"), pujas.stream().map(Puja::postor).toList());
        assertEquals(List.of(INICIO + 2000, INICIO + 1000, INICIO), pujas.stream().map(Puja::fecha).toList());
    }

    // ------------------------------------------------------------------ consultas del cliente

    @Test
    void montoMasAltoSinPujasYConPujas() {
        long id = subasta(5_000, 100, 60);
        OfertaMaxima sin = motor.montoMasAlto(id);
        assertNull(sin.monto());
        assertNull(sin.postor());
        assertEquals(0, sin.cantidadPujas());
        assertEquals(5_000, sin.precioInicial());

        motor.pujar(motor.iniciarSesion("ana"), id, 7_000);
        OfertaMaxima con = motor.montoMasAlto(id);
        assertEquals(7_000L, con.monto());
        assertEquals("ana", con.postor());
        assertEquals(1, con.cantidadPujas());
    }

    @Test
    void cierreInformaElTiempoRestanteSegunLaHoraDelServidor() {
        long id = subasta(100, 10, 60);
        reloj.avanzar(Duration.ofSeconds(15));
        EstadoCierre c = motor.cierre(id);
        assertTrue(c.abierta());
        assertEquals(INICIO + 60_000, c.fechaCierre());
        assertEquals(INICIO + 15_000, c.horaServidor());
        assertEquals(45_000, c.milisegundosRestantes());

        reloj.avanzar(Duration.ofSeconds(50));
        EstadoCierre vencida = motor.cierre(id);
        assertFalse(vencida.abierta(), "Pasada la hora de cierre ya no está abierta, aunque no se haya cerrado aún");
        assertEquals(0, vencida.milisegundosRestantes());
    }

    // ------------------------------------------------------------------ cierre y ganador

    @Test
    void despuesDeLaHoraDeCierreNoSeAdmitenPujas() {
        long id = subasta(100, 10, 60);
        Usuario ana = motor.iniciarSesion("ana");
        reloj.avanzar(Duration.ofSeconds(59));
        motor.pujar(ana, id, 100);
        reloj.avanzar(Duration.ofSeconds(1));
        // Aún no ha pasado el cierre automático, pero la hora ya llegó: se rechaza igual.
        assertCodigo(CodigoError.SUBASTA_CERRADA, () -> motor.pujar(motor.iniciarSesion("luis"), id, 1_000));
    }

    @Test
    void alVencerSeCierraYGanaLaPujaMasAlta() {
        long id = subasta(100, 10, 60);
        Usuario ana = motor.iniciarSesion("ana");
        Usuario luis = motor.iniciarSesion("luis");
        motor.pujar(ana, id, 100);
        motor.pujar(luis, id, 300);

        assertTrue(motor.cerrarVencidas().isEmpty(), "Todavía no venció");
        assertEquals(new ResultadoSubasta(id, EstadoSubasta.ABIERTA, null, null), motor.ganador(id));

        reloj.avanzar(Duration.ofSeconds(60));
        List<ResumenSubasta> cerradas = motor.cerrarVencidas();
        assertEquals(1, cerradas.size());
        assertEquals(EstadoSubasta.CERRADA, cerradas.get(0).estado());
        assertEquals("luis", cerradas.get(0).ganador());
        assertEquals(new ResultadoSubasta(id, EstadoSubasta.CERRADA, "luis", 300L), motor.ganador(id));
        assertCodigo(CodigoError.SUBASTA_CERRADA, () -> motor.pujar(ana, id, 1_000));
        assertTrue(motor.cerrarVencidas().isEmpty(), "Una subasta se cierra una sola vez");
    }

    @Test
    void nuncaHayDosPujasIgualesYElGanadorEsUnico() {
        // No puede haber dos pujas iguales (cada una supera a la anterior), así que el ganador es único.
        long id = subasta(100, 1, 60);
        motor.pujar(motor.iniciarSesion("ana"), id, 100);
        motor.pujar(motor.iniciarSesion("luis"), id, 101);
        assertCodigo(CodigoError.PUJA_INSUFICIENTE, () -> motor.pujar(motor.iniciarSesion("eva"), id, 101));
        reloj.avanzar(Duration.ofMinutes(1));
        motor.cerrarVencidas();
        assertEquals("luis", motor.ganador(id).ganador());
    }

    @Test
    void unaSubastaSinPujasCierraSinGanador() {
        long id = subasta(100, 10, 10);
        reloj.avanzar(Duration.ofSeconds(10));
        assertEquals(1, motor.cerrarVencidas().size());
        assertEquals(new ResultadoSubasta(id, EstadoSubasta.CERRADA, null, null), motor.ganador(id));
    }

    @Test
    void soloSeCierranLasSubastasVencidas() {
        long corta = subasta(100, 10, 10);
        long larga = subasta(100, 10, 3600);
        reloj.avanzar(Duration.ofSeconds(30));
        assertEquals(List.of(corta), motor.cerrarVencidas().stream().map(ResumenSubasta::id).toList());
        assertEquals(EstadoSubasta.ABIERTA, motor.ganador(larga).estado());
    }

    // ------------------------------------------------------------------ eventos

    @Test
    void avisaALosOyentesDeCadaCambioTrasConfirmarlo() {
        List<String> eventos = Collections.synchronizedList(new ArrayList<>());
        motor.agregarOyente((tipo, s) -> eventos.add(tipo + ":" + s.id() + ":" + s.cantidadPujas()));
        motor.agregarOyente((tipo, s) -> {
            throw new IllegalStateException("un oyente defectuoso no debe afectar a los demás");
        });

        long id = subasta(100, 10, 10);
        Usuario ana = motor.iniciarSesion("ana");
        motor.pujar(ana, id, 100);
        assertCodigo(CodigoError.YA_VA_GANANDO, () -> motor.pujar(ana, id, 200));
        reloj.avanzar(Duration.ofSeconds(10));
        motor.cerrarVencidas();

        assertEquals(List.of(TipoEvento.SUBASTA_CREADA + ":" + id + ":0", TipoEvento.NUEVA_PUJA + ":" + id + ":1",
                TipoEvento.SUBASTA_CERRADA + ":" + id + ":1"), eventos, "Una puja rechazada no genera aviso");
    }

    // ------------------------------------------------------------------ concurrencia

    @Test
    void pujasSimultaneasMantienenLaSubastaConsistente() throws Exception {
        long id = subasta(1_000, 100, 3600);
        int postores = 8;
        int intentosPorPostor = 15;
        List<Usuario> usuarios = new ArrayList<>();
        for (int i = 0; i < postores; i++) {
            usuarios.add(motor.iniciarSesion("postor" + i));
        }
        AtomicInteger aceptadas = new AtomicInteger();
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(postores);
        List<Future<?>> tareas = new ArrayList<>();
        for (Usuario u : usuarios) {
            tareas.add(hilos.submit(() -> {
                salida.await();
                for (int i = 0; i < intentosPorPostor; i++) {
                    // Cada postor lee la puja mínima y puja justo eso: varios compiten por el mismo monto.
                    long minimo = motor.listar().get(0).pujaMinima();
                    try {
                        motor.pujar(u, id, minimo);
                        aceptadas.incrementAndGet();
                    } catch (SubastaException e) {
                        assertTrue(e.getCodigo() == CodigoError.PUJA_INSUFICIENTE
                                || e.getCodigo() == CodigoError.YA_VA_GANANDO, "Código inesperado: " + e.getCodigo());
                    }
                }
                return null;
            }));
        }
        salida.countDown();
        for (Future<?> t : tareas) {
            t.get(60, TimeUnit.SECONDS);
        }
        hilos.shutdown();

        // El detalle viene de la más reciente a la más antigua; se invierte para recorrerlas en orden.
        List<Puja> pujas = new ArrayList<>(motor.detalle(id).pujas());
        Collections.reverse(pujas);
        assertEquals(aceptadas.get(), pujas.size(), "Cada puja aceptada quedó guardada una sola vez");
        assertTrue(pujas.size() > 1);
        assertEquals(1_000, pujas.get(0).monto());
        for (int i = 1; i < pujas.size(); i++) {
            assertTrue(pujas.get(i).monto() >= pujas.get(i - 1).monto() + 100,
                    "Cada puja supera a la anterior en el incremento mínimo: " + pujas);
            assertFalse(pujas.get(i).postor().equals(pujas.get(i - 1).postor()),
                    "Nadie se supera a sí mismo: " + pujas);
        }
        ResumenSubasta r = motor.listar().get(0);
        assertEquals(pujas.get(pujas.size() - 1).monto(), r.montoActual());
        assertEquals(pujas.get(pujas.size() - 1).postor(), r.mejorPostor());
        assertEquals(pujas.size(), r.cantidadPujas());
    }

    // ------------------------------------------------------------------ persistencia

    @Test
    void losDatosSobrevivenAUnaReconexion() {
        long id = subasta(100, 10, 60);
        motor.pujar(motor.iniciarSesion("ana"), id, 250);
        long vendedorId = motor.iniciarSesion("vendedor").id();
        db.close();

        db = DBComponentFactory.create();
        db.connect(config());
        EsquemaSubastas.preparar(db);
        MotorSubastas otro = new MotorSubastas(db, reloj);
        assertEquals(250, otro.montoMasAlto(id).monto());
        assertEquals("ana", otro.montoMasAlto(id).postor());
        assertEquals(vendedorId, otro.iniciarSesion("vendedor").id());
    }

    // ------------------------------------------------------------------ ayudas

    private static NuevaSubasta nueva(long precio, long incremento, long segundos) {
        return new NuevaSubasta("Reloj antiguo", "Con cadena, funciona", precio, incremento, segundos);
    }

    /** Crea una subasta de un vendedor fijo y devuelve su id. */
    private long subasta(long precio, long incremento, long segundos) {
        return motor.crear(motor.iniciarSesion("vendedor"), nueva(precio, incremento, segundos)).id();
    }

    static void assertCodigo(CodigoError esperado, Executable accion) {
        SubastaException e = assertThrows(SubastaException.class, accion);
        assertEquals(esperado, e.getCodigo(), e.getMessage());
    }
}
