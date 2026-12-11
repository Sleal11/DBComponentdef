package subastas.servidor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.dbcomponent.api.DBComponent;

import subastas.contrato.DatosSubasta;
import subastas.contrato.Respuesta;
import subastas.contrato.TipoEvento;

/** Reglas de negocio contra PostgreSQL real (base subastas_prueba). */
class ManejadorContratoBDTest {

    private DBComponent bd;
    private EntornoPrueba.RelojAjustable reloj;
    private EntornoPrueba.EventosGrabados eventos;
    private ManejadorContratoBD m;
    private UUID vendedor;
    private UUID ana;
    private UUID beto;
    private int categoria;

    @BeforeEach
    void preparar() {
        bd = EntornoPrueba.baseLimpia();
        reloj = new EntornoPrueba.RelojAjustable();
        eventos = new EntornoPrueba.EventosGrabados();
        m = new ManejadorContratoBD(bd, reloj, eventos, mensaje -> { });
        vendedor = usuario("vendedor", "5000");
        ana = usuario("ana", "5000");
        beto = usuario("beto", "5000");
        categoria = ((Number) bd.executeQuery("SELECT MIN(id) FROM categories").getValue(0, 0)).intValue();
        eventos.limpiar();
    }

    @AfterEach
    void cerrar() {
        bd.close();
    }

    // ------------------------------------------------------------------ Usuarios

    @Test
    void registraConHashEIniciaSesion() {
        Respuesta duplicado = m.registrarUsuario("ana", "otra@correo.com", "secreta1", "Otra Ana");
        assertFalse(duplicado.ok());

        String hash = (String) bd.executeQuery("SELECT password_hash FROM users WHERE username = 'ana'").getValue(0, 0);
        assertTrue(hash.startsWith("pbkdf2$"), "la clave nunca se guarda en texto plano");
        assertFalse(m.iniciarSesion("ana", "incorrecta").ok());
        Respuesta sesion = m.iniciarSesion("ana", "secreta1");
        assertTrue(sesion.ok());
        assertFalse(sesion.primeraFila().containsKey("password_hash"));
        assertEquals(new BigDecimal("5000.00"), sesion.primeraFila().get("balance"));
    }

    // ------------------------------------------------------------------ Subastas y pujas

    @Test
    void creaUnaSubastaActivaConHistorialYEvento() {
        String id = subasta("100.00", null, null, 0);
        Map<String, Object> detalle = m.verSubasta(id, ana).primeraFila();

        assertEquals("active", detalle.get("status"));
        assertEquals(new BigDecimal("100.00"), detalle.get("min_next_bid"));
        assertEquals(2, ((List<?>) detalle.get("status_history")).size(), "scheduled y luego active");
        assertEquals(List.of(TipoEvento.SUBASTA_CREADA, TipoEvento.SUBASTA_ACTIVADA),
                eventos.difundidos.stream().map(e -> e.tipoEvento()).toList());
    }

    @Test
    void unaSubastaProgramadaSeActivaCuandoLlegaSuHora() {
        String id = subasta("100.00", null, null, 10);
        assertEquals("scheduled", estado(id));
        assertFalse(m.pujar(ana, id, new BigDecimal("100.00")).ok());

        reloj.avanzar(Duration.ofMinutes(10));
        m.procesarVencimientos();
        assertEquals("active", estado(id));
        assertTrue(m.pujar(ana, id, new BigDecimal("100.00")).ok());
    }

    @Test
    void validaLasReglasDeUnaPuja() {
        String id = subasta("100.00", null, null, 0);

        assertFalse(m.pujar(vendedor, id, new BigDecimal("150.00")).ok(), "no se puja en la propia subasta");
        assertFalse(m.pujar(ana, id, new BigDecimal("99.99")).ok(), "la primera puja es al menos el precio inicial");
        assertFalse(m.pujar(ana, id, new BigDecimal("100.001")).ok(), "máximo dos decimales");
        assertTrue(m.pujar(ana, id, new BigDecimal("100.00")).ok());
        assertFalse(m.pujar(ana, id, new BigDecimal("200.00")).ok(), "el líder no se supera a sí mismo");
        assertFalse(m.pujar(beto, id, new BigDecimal("104.99")).ok(), "hay que superar por el incremento");
        assertFalse(m.pujar(beto, id, new BigDecimal("9000.00")).ok(), "no puede pujar más que su saldo");
        assertTrue(m.pujar(beto, id, new BigDecimal("105.00")).ok());

        assertEquals(new BigDecimal("105.00"), m.pujaMasAlta(id).primeraFila().get("amount"));
        assertEquals(1L, cuenta("SELECT COUNT(*) FROM bids WHERE is_winning"));
        assertEquals(1L, cuenta("SELECT COUNT(*) FROM notifications WHERE type = 'outbid' AND user_id = '" + ana + "'"));
    }

    @Test
    void unaPujaRechazadaNoDejaRastroNiAnunciaEventos() {
        String id = subasta("100.00", null, null, 0);
        eventos.limpiar();
        assertFalse(m.pujar(ana, id, new BigDecimal("50.00")).ok());
        assertEquals(0L, cuenta("SELECT COUNT(*) FROM bids"));
        assertTrue(eventos.difundidos.isEmpty(), "los eventos solo salen tras el commit");
    }

    @Test
    void laPujaAutomaticaDefiendeAlLiderPagandoLoJusto() {
        String id = subasta("100.00", null, null, 0);
        assertTrue(m.configurarPujaAutomatica(ana, id, new BigDecimal("300.00")).ok());
        assertEquals(new BigDecimal("100.00"), precio(id), "entra al precio inicial");

        Respuesta r = m.pujar(beto, id, new BigDecimal("150.00"));
        assertTrue(r.ok());
        assertEquals(Boolean.FALSE, r.primeraFila().get("you_are_winning"));
        assertEquals(new BigDecimal("155.00"), precio(id), "ana sube solo 150 + 5");
        assertEquals("ana", m.pujaMasAlta(id).primeraFila().get("bidder"));
    }

    @Test
    void dosPujasAutomaticasCompitenYGanaLaMayor() {
        String id = subasta("100.00", null, null, 0);
        m.configurarPujaAutomatica(ana, id, new BigDecimal("200.00"));
        m.configurarPujaAutomatica(beto, id, new BigDecimal("260.00"));

        assertEquals("beto", m.pujaMasAlta(id).primeraFila().get("bidder"));
        assertEquals(new BigDecimal("205.00"), precio(id), "el máximo de ana + el incremento");
    }

    @Test
    void conMaximosIgualesGanaQuienLoConfiguroPrimero() {
        String id = subasta("100.00", null, null, 0);
        m.configurarPujaAutomatica(ana, id, new BigDecimal("200.00"));
        reloj.avanzar(Duration.ofSeconds(5));
        m.configurarPujaAutomatica(beto, id, new BigDecimal("200.00"));

        assertEquals("ana", m.pujaMasAlta(id).primeraFila().get("bidder"));
        assertEquals(new BigDecimal("200.00"), precio(id));
    }

    @Test
    void comprarYaTerminaLaSubastaAlInstante() {
        String id = subasta("100.00", null, "400.00", 0);
        m.pujar(beto, id, new BigDecimal("120.00"));
        Respuesta compra = m.comprarYa(ana, id);

        assertTrue(compra.ok(), compra.mensaje());
        assertEquals("completed", estado(id));
        assertEquals("ana", m.ganador(id).primeraFila().get("winner"));
        assertEquals(new BigDecimal("400.00"), precio(id));
        assertFalse(m.pujar(beto, id, new BigDecimal("500.00")).ok());
        assertEquals(1L, cuenta("SELECT COUNT(*) FROM notifications WHERE type = 'won'"));
    }

    @Test
    void comprarYaDesapareceCuandoLasPujasLlegan() {
        String id = subasta("100.00", null, "150.00", 0);
        m.pujar(beto, id, new BigDecimal("150.00"));
        assertFalse(m.comprarYa(ana, id).ok());
    }

    // ------------------------------------------------------------------ Cierre por tiempo

    @Test
    void alVencerSeAdjudicaAlMejorPostor() {
        String id = subasta("100.00", null, null, 0);
        m.pujar(ana, id, new BigDecimal("100.00"));
        m.pujar(beto, id, new BigDecimal("110.00"));
        reloj.avanzar(Duration.ofMinutes(10));
        eventos.limpiar();
        m.procesarVencimientos();

        assertEquals("completed", estado(id));
        Map<String, Object> resultado = m.ganador(id).primeraFila();
        assertEquals("beto", resultado.get("winner"));
        assertEquals(new BigDecimal("110.00"), resultado.get("final_price"));
        assertEquals(TipoEvento.SUBASTA_CERRADA, eventos.difundidos.get(0).tipoEvento());
        assertTrue(eventos.destinatarios.contains(beto), "el ganador recibe su notificación en vivo");
        assertEquals(1L, cuenta("SELECT COUNT(*) FROM notifications WHERE type = 'won' AND user_id = '" + beto + "'"));
    }

    @Test
    void sinPujasOSinAlcanzarLaReservaNoHayGanador() {
        String sinPujas = subasta("100.00", null, null, 0);
        String conReserva = subasta("100.00", "500.00", null, 0);
        m.pujar(ana, conReserva, new BigDecimal("200.00"));
        assertEquals(Boolean.FALSE, m.verSubasta(conReserva, ana).primeraFila().get("reserve_met"));
        assertFalse(m.verSubasta(conReserva, ana).primeraFila().containsKey("reserve_price"), "la reserva es secreta");

        reloj.avanzar(Duration.ofMinutes(10));
        m.procesarVencimientos();
        assertEquals("ended_no_bids", estado(sinPujas));
        assertEquals("ended_reserve_not_met", estado(conReserva));
        assertNull(m.ganador(conReserva).primeraFila().get("winner"));
    }

    @Test
    void avisaUnaSolaVezQueLaSubastaEstaPorTerminar() {
        String id = subasta("100.00", null, null, 0);
        m.seguirSubasta(ana, id);
        reloj.avanzar(Duration.ofMinutes(6));
        m.procesarVencimientos();
        reloj.avanzar(Duration.ofMinutes(1));
        m.procesarVencimientos();

        assertEquals(1L, cuenta("SELECT COUNT(*) FROM notifications WHERE type = 'ending_soon'"));
    }

    @Test
    void soloElVendedorCancelaYSoloSinPujas() {
        String id = subasta("100.00", null, null, 0);
        assertFalse(m.cancelarSubasta(ana, id).ok());
        assertTrue(m.cancelarSubasta(vendedor, id).ok());
        assertEquals("cancelled", estado(id));

        String otra = subasta("100.00", null, null, 0);
        m.pujar(ana, otra, new BigDecimal("100.00"));
        assertFalse(m.cancelarSubasta(vendedor, otra).ok());
    }

    // ------------------------------------------------------------------ Pagos

    @Test
    void elGanadorPagaUnaVezYElVendedorRecibeMenosLaComision() {
        String id = subasta("100.00", null, null, 0);
        m.pujar(ana, id, new BigDecimal("200.00"));
        assertFalse(m.pagarSubasta(ana, id).ok(), "aún no está adjudicada");
        reloj.avanzar(Duration.ofMinutes(10));
        m.procesarVencimientos();

        assertFalse(m.pagarSubasta(beto, id).ok(), "solo paga el ganador");
        Respuesta pago = m.pagarSubasta(ana, id);
        assertTrue(pago.ok(), pago.mensaje());
        assertEquals(new BigDecimal("10.00"), pago.primeraFila().get("fee_amount"));
        assertTrue(pago.primeraFila().get("transaction_reference").toString().startsWith("PAY-20261211-"));
        assertFalse(m.pagarSubasta(ana, id).ok(), "no se paga dos veces");

        assertEquals(new BigDecimal("4800.00"), saldo(ana));
        assertEquals(new BigDecimal("5190.00"), saldo(vendedor));
        assertEquals(1, m.listarPagos(vendedor).datos().size());
    }

    // ------------------------------------------------------------------ Seguimiento y notificaciones

    @Test
    void seguirListarYMarcarNotificacionesComoLeidas() {
        String id = subasta("100.00", null, null, 0);
        assertTrue(m.seguirSubasta(ana, id).ok());
        assertEquals(1, m.listarSeguidas(ana).datos().size());
        assertTrue(m.dejarDeSeguir(ana, id).ok());
        assertFalse(m.dejarDeSeguir(ana, id).ok());

        assertFalse(m.listarNotificaciones(ana).datos().isEmpty(), "bienvenida y recarga");
        assertTrue(m.marcarNotificacionesLeidas(ana).ok());
        assertEquals(0L, m.verPerfil(ana).primeraFila().get("unread_notifications"));
    }

    // ------------------------------------------------------------------ Ayudas

    private UUID usuario(String nombre, String saldo) {
        Respuesta r = m.registrarUsuario(nombre, nombre + "@correo.com", "secreta1", "Usuario " + nombre);
        assertTrue(r.ok(), r.mensaje());
        UUID id = UUID.fromString(r.primeraFila().get("id").toString());
        assertTrue(m.recargarSaldo(id, new BigDecimal(saldo)).ok());
        return id;
    }

    private String subasta(String inicial, String reserva, String compraYa, int minutosParaIniciar) {
        DatosSubasta datos = new DatosSubasta("Reloj antiguo", "Funciona", categoria, "used", new BigDecimal(inicial),
                reserva == null ? null : new BigDecimal(reserva), compraYa == null ? null : new BigDecimal(compraYa),
                new BigDecimal("5.00"), minutosParaIniciar, 10, List.of("https://example.com/reloj.png"));
        Respuesta r = m.crearSubasta(vendedor, datos);
        assertTrue(r.ok(), r.mensaje());
        return r.primeraFila().get("id").toString();
    }

    private String estado(String id) {
        return (String) m.ganador(id).primeraFila().get("status");
    }

    private BigDecimal precio(String id) {
        return (BigDecimal) m.ganador(id).primeraFila().get("current_price");
    }

    private BigDecimal saldo(UUID usuario) {
        return (BigDecimal) m.verPerfil(usuario).primeraFila().get("balance");
    }

    private long cuenta(String sql) {
        return ((Number) bd.executeQuery(sql).getValue(0, 0)).longValue();
    }
}
