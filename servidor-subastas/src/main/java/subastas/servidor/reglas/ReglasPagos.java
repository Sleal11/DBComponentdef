package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Pago de una subasta ganada (tabla {@code payments_transactions}). El saldo de los usuarios es
 * un monedero simulado: el ganador paga el precio final y el vendedor recibe ese monto menos la
 * comisión de la plataforma.
 */
public final class ReglasPagos {

    /** Comisión de la plataforma: 5 %. */
    public static final BigDecimal COMISION = new BigDecimal("0.05");
    static final String METODO_PAGO = "saldo";

    private static final DateTimeFormatter FECHA_REFERENCIA = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final Operacion op;

    public ReglasPagos(Operacion op) {
        this.op = op;
    }

    public Map<String, Object> pagar(UUID pagador, UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        if (s.estado() != EstadoSubasta.COMPLETED) {
            throw new ReglaNegocioException("Solo se pueden pagar subastas adjudicadas.");
        }
        if (!pagador.equals(s.idGanador())) {
            throw new ReglaNegocioException("Solo el ganador puede pagar esta subasta.");
        }
        if (op.contar("pago.contarCompletados", idSubasta) > 0) {
            throw new ReglaNegocioException("Esta subasta ya fue pagada.");
        }
        BigDecimal monto = s.precioActual();
        Usuario.cargar(op, pagador).exigirSaldo(monto);
        if (op.actualizar("usuario.descontarSaldo", monto, pagador, monto) != 1) {
            throw new ReglaNegocioException("Saldo insuficiente para pagar " + Valores.dinero(monto) + ".");
        }
        BigDecimal comision = monto.multiply(COMISION).setScale(2, RoundingMode.HALF_UP);
        BigDecimal neto = monto.subtract(comision);
        op.actualizar("usuario.sumarSaldo", neto, s.idVendedor());

        String referencia = "PAY-" + op.ahora().format(FECHA_REFERENCIA) + "-"
                + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        op.insertar("pago.insertar", idSubasta, pagador, monto, comision, METODO_PAGO, referencia, op.ahora());

        op.notificar(pagador, idSubasta, TipoNotificacion.PAYMENT_UPDATE,
                "Pagaste " + Valores.dinero(monto) + " por «" + s.titulo() + "». Referencia " + referencia + ".");
        op.notificar(s.idVendedor(), idSubasta, TipoNotificacion.PAYMENT_UPDATE,
                "Recibiste " + Valores.dinero(neto) + " por «" + s.titulo() + "» (comisión "
                        + Valores.dinero(comision) + "). Referencia " + referencia + ".");

        Map<String, Object> recibo = new LinkedHashMap<>();
        recibo.put("transaction_reference", referencia);
        recibo.put("auction", s.titulo());
        recibo.put("amount", monto);
        recibo.put("fee_amount", comision);
        recibo.put("seller_receives", neto);
        recibo.put("payment_method", METODO_PAGO);
        recibo.put("transaction_status", "completed");
        return recibo;
    }

    /** @return pagos hechos por el usuario y pagos recibidos por sus subastas */
    public List<Map<String, Object>> listar(UUID usuario) {
        return op.filas("pago.listarPorUsuario", usuario, usuario);
    }
}
