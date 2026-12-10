package com.subastas.cliente.contrato;

import com.subastas.cliente.ServidorDePrueba;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba del <b>contrato</b> {@link ServicioSubastas}: las mismas pruebas se ejecutan con la sesión
 * local del servidor y con el cliente remoto por socket. Si las dos pasan, quien use el contrato
 * obtiene el mismo comportamiento con cualquiera de las dos implementaciones (polimorfismo).
 */
abstract class AbstractContratoServicioTest {

    @TempDir
    Path carpeta;

    protected ServidorDePrueba servidor;
    private final List<ServicioSubastas> abiertas = new ArrayList<>();

    /** @return una sesión nueva del contrato, conectada al {@link #servidor} */
    protected abstract ServicioSubastas nuevaSesion();

    @BeforeEach
    void arrancar() {
        servidor = new ServidorDePrueba(carpeta);
    }

    @AfterEach
    void detener() {
        abiertas.forEach(s -> {
            try {
                s.cerrarSesion();
            } catch (SubastaException e) {
                // ya cerrada
            }
        });
        servidor.close();
    }

    private ServicioSubastas sesion(String nombre) {
        ServicioSubastas s = nuevaSesion();
        abiertas.add(s);
        Usuario u = s.iniciarSesion(nombre);
        assertEquals(nombre, u.nombre());
        return s;
    }

    @Test
    void sinIniciarSesionNoSePuedeOperar() {
        ServicioSubastas s = nuevaSesion();
        abiertas.add(s);
        assertCodigo(CodigoError.NO_IDENTIFICADO, s::listarSubastas);
        assertCodigo(CodigoError.NO_IDENTIFICADO, () -> s.pujar(1, 100));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> s.iniciarSesion("a b"));
    }

    @Test
    void elMismoNombreEsElMismoUsuario() {
        assertEquals(sesion("ana").listarSubastas(), List.of());
        Usuario primera = nuevaSesionCon("ana");
        Usuario segunda = nuevaSesionCon("ana");
        assertEquals(primera, segunda);
    }

    @Test
    void publicarConsultarYPujar() {
        ServicioSubastas eva = sesion("eva");
        ServicioSubastas ana = sesion("ana");
        ServicioSubastas luis = sesion("luis");

        ResumenSubasta s = eva.crearSubasta(new NuevaSubasta("Cámara réflex", "Con 2 lentes", 30_000, 1_000, 120));
        assertEquals("eva", s.vendedor());
        assertEquals(ServidorDePrueba.INICIO + 120_000, s.fechaCierre());
        assertEquals(List.of(s), ana.listarSubastas());

        OfertaMaxima sinPujas = ana.consultarMontoMasAlto(s.id());
        assertNull(sinPujas.monto());
        assertEquals(30_000, sinPujas.precioInicial());

        Puja p1 = ana.pujar(s.id(), 30_000);
        assertEquals("ana", p1.postor());
        Puja p2 = luis.pujar(s.id(), 31_500);
        assertEquals(31_500, p2.monto());

        OfertaMaxima max = eva.consultarMontoMasAlto(s.id());
        assertEquals(31_500L, max.monto());
        assertEquals("luis", max.postor());
        assertEquals(2, max.cantidadPujas());

        DetalleSubasta d = ana.verSubasta(s.id());
        assertEquals("Con 2 lentes", d.descripcion());
        assertEquals(List.of(31_500L, 30_000L), d.pujas().stream().map(Puja::monto).toList());
        assertEquals(32_500, d.resumen().pujaMinima());

        EstadoCierre c = luis.consultarCierre(s.id());
        assertTrue(c.abierta());
        assertEquals(120_000, c.milisegundosRestantes());
        assertEquals(new ResultadoSubasta(s.id(), EstadoSubasta.ABIERTA, null, null), luis.consultarGanador(s.id()));
    }

    @Test
    void lasReglasSeRespetanConElMismoCodigoDeError() {
        ServicioSubastas eva = sesion("eva");
        ServicioSubastas ana = sesion("ana");
        long id = eva.crearSubasta(new NuevaSubasta("Mesa", "", 5_000, 500, 60)).id();

        assertCodigo(CodigoError.PUJA_PROPIA, () -> eva.pujar(id, 9_000));
        assertCodigo(CodigoError.PUJA_INSUFICIENTE, () -> ana.pujar(id, 4_999));
        ana.pujar(id, 5_000);
        assertCodigo(CodigoError.YA_VA_GANANDO, () -> ana.pujar(id, 6_000));
        assertCodigo(CodigoError.PUJA_INSUFICIENTE, () -> sesion("luis").pujar(id, 5_499));
        assertCodigo(CodigoError.SUBASTA_NO_EXISTE, () -> ana.verSubasta(999));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> ana.pujar(id, -1));
        assertCodigo(CodigoError.DATOS_INVALIDOS, () -> eva.crearSubasta(new NuevaSubasta("", "", 1, 1, 60)));

        SubastaException e = assertThrows(SubastaException.class, () -> ana.pujar(id, 6_000));
        assertTrue(e.getMessage().contains("$50.00"), "El mensaje del servidor llega intacto: " + e.getMessage());
    }

    @Test
    void alCerrarSeConoceElGanadorYNoSeAdmitenMasPujas() throws InterruptedException {
        ServicioSubastas eva = sesion("eva");
        ServicioSubastas ana = sesion("ana");
        ServicioSubastas luis = sesion("luis");
        long id = eva.crearSubasta(new NuevaSubasta("Lámpara", "", 1_000, 100, 30)).id();
        ana.pujar(id, 1_000);
        luis.pujar(id, 1_200);
        ana.pujar(id, 1_300);

        servidor.avanzar(Duration.ofSeconds(30));
        assertCodigo(CodigoError.SUBASTA_CERRADA, () -> luis.pujar(id, 5_000));
        assertFalse(eva.consultarCierre(id).abierta());

        ResultadoSubasta r = esperarCierre(eva, id);
        assertEquals(new ResultadoSubasta(id, EstadoSubasta.CERRADA, "ana", 1_300L), r);
        assertEquals("ana", luis.listarSubastas().get(0).ganador());
    }

    @Test
    void cerrarSesionVariasVecesNoFalla() {
        ServicioSubastas s = sesion("rosa");
        s.cerrarSesion();
        s.cerrarSesion();
        assertThrows(SubastaException.class, s::listarSubastas);
    }

    // ------------------------------------------------------------------ ayudas

    private Usuario nuevaSesionCon(String nombre) {
        ServicioSubastas s = nuevaSesion();
        abiertas.add(s);
        return s.iniciarSesion(nombre);
    }

    /** Espera a que el cierre automático (cada 250 ms) cierre la subasta. */
    static ResultadoSubasta esperarCierre(ServicioSubastas s, long id) throws InterruptedException {
        long limite = System.currentTimeMillis() + 5_000;
        while (true) {
            ResultadoSubasta r = s.consultarGanador(id);
            if (r.estado() == EstadoSubasta.CERRADA) {
                return r;
            }
            assertTrue(System.currentTimeMillis() < limite, "La subasta no se cerró a tiempo");
            Thread.sleep(50);
        }
    }

    static void assertCodigo(CodigoError esperado, Executable accion) {
        SubastaException e = assertThrows(SubastaException.class, accion);
        assertEquals(esperado, e.getCodigo(), e.getMessage());
    }
}
