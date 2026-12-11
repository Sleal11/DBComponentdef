package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import subastas.contrato.TipoEvento;

/**
 * Pujas manuales, «Comprar ya» y pujas automáticas (proxy bidding al estilo eBay).
 *
 * <p>Puja automática: el usuario guarda un máximo secreto en {@code autobids}. Cada vez que
 * alguien lo supera, el sistema puja por él lo justo (precio del rival + incremento) sin pasar
 * de su máximo. Si dos máximos empatan gana el que se configuró primero.</p>
 */
public final class ReglasPujas {

    /** Tope de vueltas del duelo de pujas automáticas (protección contra bucles). */
    private static final int MAX_RONDAS = 100;

    private final Operacion op;

    public ReglasPujas(Operacion op) {
        this.op = op;
    }

    /** Puja manual. */
    public void pujar(UUID postor, UUID idSubasta, BigDecimal monto) {
        BigDecimal valor = Valores.montoPositivo(monto, "el monto de la puja");
        Subasta s = Subasta.cargar(op, idSubasta);
        validarPostor(s, postor);
        Map<String, Object> lider = op.fila("puja.ganadora", idSubasta);
        if (lider != null && postor.equals(Valores.uuid(lider.get("bidder_id")))) {
            throw new ReglaNegocioException("Ya vas ganando esta subasta. Para subir tu límite usa una puja automática.");
        }
        BigDecimal minimo = ReglasSubastas.siguienteMinimo(op, s);
        if (valor.compareTo(minimo) < 0) {
            throw new ReglaNegocioException("La puja mínima es " + Valores.dinero(minimo) + ".");
        }
        Usuario.cargar(op, postor).exigirSaldo(valor);
        registrarPuja(s, postor, valor, false);
        resolverAutomaticas(idSubasta);
    }

    /** Compra inmediata al precio {@code buy_now_price}: la subasta termina y se adjudica. */
    public void comprarYa(UUID comprador, UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        validarPostor(s, comprador);
        if (s.precioCompraYa() == null) {
            throw new ReglaNegocioException("Esta subasta no tiene opción «Comprar ya».");
        }
        boolean hayPujas = op.fila("puja.ganadora", idSubasta) != null;
        if (hayPujas && s.precioActual().compareTo(s.precioCompraYa()) >= 0) {
            throw new ReglaNegocioException("«Comprar ya» dejó de estar disponible: las pujas alcanzaron ese precio.");
        }
        BigDecimal precio = s.precioCompraYa();
        Usuario comprador0 = Usuario.cargar(op, comprador);
        comprador0.exigirSaldo(precio);
        registrarPuja(s, comprador, precio, false);
        ReglasCierre cierre = new ReglasCierre(op);
        cierre.adjudicar(s, comprador, precio, comprador,
                "Comprada con «Comprar ya» por " + comprador0.nombreUsuario() + " en " + Valores.dinero(precio));
        cierre.notificarCierre(s, EstadoSubasta.COMPLETED, comprador, comprador0.nombreUsuario(), precio);
    }

    /** Guarda (o sube) el máximo de la puja automática y la pone a competir de inmediato. */
    public void configurarAutomatica(UUID postor, UUID idSubasta, BigDecimal montoMaximo) {
        BigDecimal maximo = Valores.montoPositivo(montoMaximo, "el monto máximo");
        Subasta s = Subasta.cargar(op, idSubasta);
        validarPostor(s, postor);
        Map<String, Object> lider = op.fila("puja.ganadora", idSubasta);
        boolean soyLider = lider != null && postor.equals(Valores.uuid(lider.get("bidder_id")));
        BigDecimal minimo = soyLider ? s.precioActual().add(s.incrementoMinimo()) : ReglasSubastas.siguienteMinimo(op, s);
        if (maximo.compareTo(minimo) < 0) {
            throw new ReglaNegocioException("El máximo debe ser al menos " + Valores.dinero(minimo) + ".");
        }
        Usuario.cargar(op, postor).exigirSaldo(maximo);
        op.actualizar("autopuja.guardar", idSubasta, postor, maximo, op.ahora());
        op.actualizar("seguimiento.insertar", postor, idSubasta);
        resolverAutomaticas(idSubasta);
    }

    /** @return la puja que va ganando, o {@code null} si no hay pujas */
    public Map<String, Object> pujaMasAlta(UUID idSubasta) {
        Subasta.cargar(op, idSubasta);
        return op.fila("puja.ganadora", idSubasta);
    }

    /** @return estado, ganador (si lo hay) y precio final o actual */
    public Map<String, Object> ganador(UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("auction_id", s.id());
        fila.put("title", s.titulo());
        fila.put("status", s.estado().codigo());
        fila.put("winner", s.ganador());
        fila.put("final_price", s.estado() == EstadoSubasta.COMPLETED ? s.precioActual() : null);
        Map<String, Object> lider = op.fila("puja.ganadora", idSubasta);
        fila.put("current_leader", lider == null ? null : lider.get("bidder"));
        fila.put("current_price", s.precioActual());
        return fila;
    }

    /** @return segundos restantes y su texto legible */
    public Map<String, Object> tiempoRestante(UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        LocalDateTime referencia = s.estado() == EstadoSubasta.SCHEDULED ? s.inicio() : s.fin();
        long segundos = s.estado().esFinal() ? 0 : Math.max(0, Duration.between(op.ahora(), referencia).getSeconds());
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("auction_id", s.id());
        fila.put("title", s.titulo());
        fila.put("status", s.estado().codigo());
        fila.put("starts_at", s.inicio());
        fila.put("ends_at", s.fin());
        fila.put("seconds_left", segundos);
        fila.put("time_left", new ReglasSubastas(op).tiempoRestanteTexto(s));
        return fila;
    }

    // ------------------------------------------------------------------ Internos

    private void validarPostor(Subasta s, UUID postor) {
        s.exigirActiva(op.ahora());
        if (s.idVendedor().equals(postor)) {
            throw new ReglaNegocioException("No puedes pujar en tu propia subasta.");
        }
    }

    /**
     * Guarda la puja como ganadora: desmarca la anterior, actualiza {@code current_price}, el
     * postor pasa a seguir la subasta, se avisa a quien fue superado y se anuncia a todos.
     */
    private void registrarPuja(Subasta s, UUID postor, BigDecimal monto, boolean automatica) {
        Map<String, Object> liderAnterior = op.fila("puja.ganadora", s.id());
        op.actualizar("puja.desmarcarGanadora", s.id());
        op.insertar("puja.insertar", s.id(), postor, monto, op.ahora());
        op.actualizar("subasta.actualizarPrecio", monto, s.id());
        op.actualizar("seguimiento.insertar", postor, s.id());
        String nombre = Usuario.cargar(op, postor).nombreUsuario();
        if (liderAnterior != null) {
            UUID anterior = Valores.uuid(liderAnterior.get("bidder_id"));
            if (!anterior.equals(postor)) {
                op.notificar(anterior, s.id(), TipoNotificacion.OUTBID,
                        "Superaron tu puja en «" + s.titulo() + "»: ahora va en " + Valores.dinero(monto) + ".");
            }
        }
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("auction_id", s.id());
        datos.put("title", s.titulo());
        datos.put("bidder", nombre);
        datos.put("amount", monto);
        datos.put("automatic", automatica);
        op.difundir(TipoEvento.NUEVA_PUJA, nombre + " pujó " + Valores.dinero(monto) + " en «" + s.titulo() + "»"
                + (automatica ? " (automática)" : ""), datos);
    }

    /** Un máximo configurado, limitado por el saldo actual de su dueño. */
    private record Automatica(UUID postor, BigDecimal efectivo, LocalDateTime creada) {

        /** Gana el máximo mayor; si empatan, el que se configuró antes. */
        boolean vence(Automatica otra) {
            int comparacion = efectivo.compareTo(otra.efectivo);
            return comparacion > 0 || (comparacion == 0 && !creada.isAfter(otra.creada));
        }
    }

    /** Duelo de pujas automáticas hasta que nadie pueda superar al líder. */
    private void resolverAutomaticas(UUID idSubasta) {
        for (int ronda = 0; ronda < MAX_RONDAS; ronda++) {
            Subasta s = Subasta.cargar(op, idSubasta);
            Map<String, Object> lider = op.fila("puja.ganadora", idSubasta);
            UUID idLider = lider == null ? null : Valores.uuid(lider.get("bidder_id"));
            BigDecimal minimo = ReglasSubastas.siguienteMinimo(op, s);

            List<Automatica> automaticas = new ArrayList<>();
            for (Map<String, Object> f : op.filas("autopuja.porSubasta", idSubasta)) {
                BigDecimal maximo = Valores.decimal(f.get("max_amount"));
                BigDecimal saldo = Valores.decimal(f.get("balance"));
                automaticas.add(new Automatica(Valores.uuid(f.get("bidder_id")), maximo.min(saldo),
                        Valores.fecha(f.get("created_at"))));
            }
            automaticas.sort(Comparator.comparing(Automatica::efectivo).reversed()
                    .thenComparing(Automatica::creada));

            Automatica delLider = automaticas.stream().filter(a -> a.postor().equals(idLider)).findFirst().orElse(null);
            Automatica retador = automaticas.stream()
                    .filter(a -> !a.postor().equals(idLider) && a.efectivo().compareTo(minimo) >= 0)
                    .findFirst().orElse(null);
            if (retador == null) {
                return;
            }
            if (delLider != null && delLider.vence(retador)) {
                // El líder se defiende: sube justo por encima del máximo del retador.
                BigDecimal monto = retador.efectivo().add(s.incrementoMinimo()).min(delLider.efectivo());
                registrarPuja(s, delLider.postor(), monto, true);
                op.notificar(retador.postor(), idSubasta, TipoNotificacion.OUTBID,
                        "Tu puja automática en «" + s.titulo() + "» fue superada; el precio va en "
                                + Valores.dinero(monto) + ".");
            } else {
                // El retador toma la delantera pagando lo mínimo necesario.
                BigDecimal referencia = delLider != null ? delLider.efectivo() : (lider != null ? s.precioActual() : null);
                BigDecimal monto = referencia == null
                        ? minimo
                        : referencia.add(s.incrementoMinimo()).min(retador.efectivo()).max(minimo);
                registrarPuja(s, retador.postor(), monto, true);
            }
        }
    }
}
