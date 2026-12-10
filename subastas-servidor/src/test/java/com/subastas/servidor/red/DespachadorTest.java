package com.subastas.servidor.red;

import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.mensajes.Peticiones;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * El despachador traduce peticiones en llamadas al contrato y resultados (o errores) en
 * respuestas, sin saber nada de la base de datos: se prueba con un servicio falso.
 */
class DespachadorTest {

    private final CodecProtocolo codec = new CodecProtocolo();
    private final Despachador despachador = new Despachador(codec);
    private final ServicioFalso servicio = new ServicioFalso();

    @Test
    void cadaOperacionLlamaAlMetodoDelContratoConSusDatos() {
        Mensaje r = atender(1, Operacion.INICIAR_SESION, new Peticiones.Sesion("ana"));
        assertTrue(r.ok());
        assertEquals(1L, r.id());
        assertEquals(new Usuario(7, "ana"), codec.leer(r.datos(), Usuario.class));

        atender(2, Operacion.LISTAR_SUBASTAS, null);
        atender(3, Operacion.VER_SUBASTA, new Peticiones.Subasta(5));
        atender(4, Operacion.CREAR_SUBASTA, new NuevaSubasta("Lámpara", "", 100, 10, 60));
        Mensaje puja = atender(5, Operacion.PUJAR, new Peticiones.Pujar(5, 2_500));
        atender(6, Operacion.MONTO_MAS_ALTO, new Peticiones.Subasta(5));
        atender(7, Operacion.GANADOR, new Peticiones.Subasta(5));
        atender(8, Operacion.CIERRE, new Peticiones.Subasta(5));
        Mensaje fin = atender(9, Operacion.CERRAR_SESION, null);

        assertEquals(List.of("iniciarSesion ana", "listarSubastas", "verSubasta 5", "crearSubasta Lámpara",
                "pujar 5 2500", "consultarMontoMasAlto 5", "consultarGanador 5", "consultarCierre 5",
                "cerrarSesion"), servicio.llamadas);
        assertEquals(2_500, codec.leer(puja.datos(), Puja.class).monto());
        assertTrue(fin.ok());
        assertNull(fin.datos());
    }

    @Test
    void unErrorDelServicioViajaConSuCodigo() {
        servicio.error = new SubastaException(CodigoError.PUJA_INSUFICIENTE, "La puja mínima es $30.00.");
        Mensaje r = atender(10, Operacion.PUJAR, new Peticiones.Pujar(5, 1));
        assertFalse(r.ok());
        assertEquals(10L, r.id());
        assertEquals(CodigoError.PUJA_INSUFICIENTE, r.error().codigo());
        assertEquals("La puja mínima es $30.00.", r.error().mensaje());
    }

    @Test
    void unFalloInesperadoSeConvierteEnErrorDelServidor() {
        servicio.error = new IllegalStateException("se rompió algo");
        Mensaje r = atender(11, Operacion.LISTAR_SUBASTAS, null);
        assertFalse(r.ok());
        assertEquals(CodigoError.ERROR_SERVIDOR, r.error().codigo());
    }

    @Test
    void operacionDesconocidaODatosQueFaltanSonDatosInvalidos() {
        Mensaje desconocida = despachador.atender(servicio,
                new Mensaje(12L, "BORRAR_TODO", null, null, null, null));
        assertEquals(CodigoError.DATOS_INVALIDOS, desconocida.error().codigo());

        Mensaje sinDatos = atender(13, Operacion.PUJAR, null);
        assertEquals(CodigoError.DATOS_INVALIDOS, sinDatos.error().codigo());

        Mensaje datosMalos = despachador.atender(servicio, Mensaje.peticion(14, Operacion.VER_SUBASTA,
                codec.aDatos(new Peticiones.Sesion("no es una subasta"))));
        assertEquals(CodigoError.DATOS_INVALIDOS, datosMalos.error().codigo());
        assertTrue(servicio.llamadas.isEmpty(), "No se llama al servicio con datos no válidos");
    }

    private Mensaje atender(long id, Operacion op, Object datos) {
        Mensaje respuesta = despachador.atender(servicio, Mensaje.peticion(id, op, codec.aDatos(datos)));
        assertTrue(respuesta.esRespuesta());
        // La respuesta siempre se puede codificar y volver a leer.
        Mensaje leida = codec.decodificar(codec.codificar(respuesta));
        assertEquals(respuesta.id(), leida.id());
        assertEquals(respuesta.ok(), leida.ok());
        assertEquals(respuesta.error(), leida.error());
        return respuesta;
    }

    /** Servicio que anota cada llamada y devuelve datos fijos (o lanza el error indicado). */
    private static final class ServicioFalso implements ServicioSubastas {
        final List<String> llamadas = new ArrayList<>();
        RuntimeException error;
        private final ResumenSubasta resumen = new ResumenSubasta(5, "Lámpara", "eva", 100, 10, 100, 0, null,
                1_000, EstadoSubasta.ABIERTA, null);

        private <T> T anotar(String llamada, T resultado) {
            if (error != null) {
                throw error;
            }
            llamadas.add(llamada);
            return resultado;
        }

        @Override
        public Usuario iniciarSesion(String nombre) {
            return anotar("iniciarSesion " + nombre, new Usuario(7, nombre));
        }

        @Override
        public List<ResumenSubasta> listarSubastas() {
            return anotar("listarSubastas", List.of(resumen));
        }

        @Override
        public DetalleSubasta verSubasta(long subastaId) {
            return anotar("verSubasta " + subastaId, new DetalleSubasta(resumen, "", 0, List.of()));
        }

        @Override
        public ResumenSubasta crearSubasta(NuevaSubasta datos) {
            return anotar("crearSubasta " + datos.titulo(), resumen);
        }

        @Override
        public Puja pujar(long subastaId, long monto) {
            return anotar("pujar " + subastaId + " " + monto, new Puja(1, subastaId, "ana", monto, 0));
        }

        @Override
        public OfertaMaxima consultarMontoMasAlto(long subastaId) {
            return anotar("consultarMontoMasAlto " + subastaId, new OfertaMaxima(subastaId, null, null, 0, 100));
        }

        @Override
        public ResultadoSubasta consultarGanador(long subastaId) {
            return anotar("consultarGanador " + subastaId,
                    new ResultadoSubasta(subastaId, EstadoSubasta.ABIERTA, null, null));
        }

        @Override
        public EstadoCierre consultarCierre(long subastaId) {
            return anotar("consultarCierre " + subastaId, new EstadoCierre(subastaId, 1_000, 0, true));
        }

        @Override
        public void cerrarSesion() {
            anotar("cerrarSesion", null);
        }
    }

}
