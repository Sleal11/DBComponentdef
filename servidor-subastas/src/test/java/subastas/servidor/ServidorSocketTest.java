package subastas.servidor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import subastas.cliente.ClienteSocketSubastas;
import subastas.contrato.DatosSubasta;
import subastas.contrato.EventoServidor;
import subastas.contrato.Respuesta;
import subastas.contrato.TipoEvento;

/** Prueba de punta a punta: servidor real + dos clientes por socket. */
class ServidorSocketTest {

    private ServidorSubastas servidor;
    private final ClienteSocketSubastas vendedor = new ClienteSocketSubastas();
    private final ClienteSocketSubastas postor = new ClienteSocketSubastas();
    private final LinkedBlockingQueue<EventoServidor> eventosVendedor = new LinkedBlockingQueue<>();

    @BeforeEach
    void arrancar() throws Exception {
        EntornoPrueba.baseLimpia().close();
        servidor = new ServidorSubastas(EntornoPrueba.configuracion(EntornoPrueba.BD_PRUEBA),
                Clock.systemDefaultZone(), mensaje -> { });
        vendedor.setOyenteEventos(eventosVendedor::add);
        vendedor.conectar("localhost", servidor.puerto());
        postor.conectar("localhost", servidor.puerto());
    }

    @AfterEach
    void detener() {
        vendedor.close();
        postor.close();
        if (servidor != null) {
            servidor.close();
        }
    }

    @Test
    void sinSesionSoloSePuedeConsultar() {
        assertTrue(postor.listarSubastas(null).ok());
        assertTrue(postor.listarCategorias().ok());
        Respuesta puja = postor.pujar("00000000-0000-0000-0000-000000000000", BigDecimal.TEN);
        assertFalse(puja.ok());
        assertTrue(puja.mensaje().contains("iniciar sesión"));
        assertFalse(postor.verPerfil().ok());
    }

    @Test
    void unaPujaLlegaEnVivoAlOtroCliente() throws Exception {
        entrar(vendedor, "vende");
        entrar(postor, "compra");
        int categoria = Integer.parseInt(vendedor.listarCategorias().primeraFila().get("id").toString());
        Respuesta creada = vendedor.crearSubasta(new DatosSubasta("Bicicleta", "Rodado 26",  categoria, "used",
                new BigDecimal("80.00"), null, null, new BigDecimal("2.00"), 0, 5, List.of()));
        assertTrue(creada.ok(), creada.mensaje());
        String id = creada.primeraFila().get("id").toString();
        eventosVendedor.clear();

        Respuesta puja = postor.pujar(id, new BigDecimal("80.00"));
        assertTrue(puja.ok(), puja.mensaje());

        EventoServidor primero = eventosVendedor.poll(5, TimeUnit.SECONDS);
        assertEquals(TipoEvento.NUEVA_PUJA, primero.tipoEvento());
        assertEquals("compra", primero.datos().get("bidder"));
        assertEquals(1, postor.listarSeguidas().datos().size(), "quien puja sigue la subasta");
        assertEquals(new BigDecimal("80.00"), vendedor.pujaMasAlta(id).primeraFila().get("amount"));
    }

    private static void entrar(ClienteSocketSubastas cliente, String nombre) {
        assertTrue(cliente.registrarUsuario(nombre, nombre + "@correo.com", "secreta1", "Persona " + nombre).ok());
        assertTrue(cliente.iniciarSesion(nombre, "secreta1").ok());
        assertTrue(cliente.recargarSaldo(new BigDecimal("1000")).ok());
    }
}
