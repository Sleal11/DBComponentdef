package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import subastas.contrato.TipoEvento;

/**
 * Ciclo de vida por tiempo: activar las programadas, avisar las que están por terminar y cerrar
 * las vencidas decidiendo el resultado (sin pujas, reserva no alcanzada o adjudicada).
 */
public final class ReglasCierre {

    /** Minutos antes del fin en que se envía el aviso {@code ending_soon}. */
    public static final int MINUTOS_AVISO_FIN = 5;

    private final Operacion op;

    public ReglasCierre(Operacion op) {
        this.op = op;
    }

    /** scheduled → active cuando llega {@code starts_at}. */
    public void activar(UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        if (s.estado() != EstadoSubasta.SCHEDULED || op.ahora().isBefore(s.inicio())) {
            return;
        }
        op.cambiarEstado(s, EstadoSubasta.ACTIVE, null, "Inicio de la subasta");
        op.difundir(TipoEvento.SUBASTA_ACTIVADA, "Empezó la subasta «" + s.titulo() + "»",
                Map.of("auction_id", s.id(), "title", s.titulo()));
    }

    /** Cierra una subasta activa cuyo {@code ends_at} ya pasó. */
    public void cerrar(UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        if (s.estado() != EstadoSubasta.ACTIVE || op.ahora().isBefore(s.fin())) {
            return;
        }
        Map<String, Object> lider = op.fila("puja.ganadora", idSubasta);
        if (lider == null) {
            op.cambiarEstado(s, EstadoSubasta.ENDED_NO_BIDS, null, "Cierre por tiempo: nadie pujó");
            notificarCierre(s, EstadoSubasta.ENDED_NO_BIDS, null, null, s.precioActual());
        } else if (!s.reservaAlcanzada()) {
            op.cambiarEstado(s, EstadoSubasta.ENDED_RESERVE_NOT_MET, null, "Cierre por tiempo: no se alcanzó la reserva");
            notificarCierre(s, EstadoSubasta.ENDED_RESERVE_NOT_MET, null, null, s.precioActual());
        } else {
            UUID ganador = Valores.uuid(lider.get("bidder_id"));
            String nombre = (String) lider.get("bidder");
            adjudicar(s, ganador, s.precioActual(), null,
                    "Cierre por tiempo: gana " + nombre + " con " + Valores.dinero(s.precioActual()));
            notificarCierre(s, EstadoSubasta.COMPLETED, ganador, nombre, s.precioActual());
        }
    }

    /** active → completed con ganador y precio final. */
    void adjudicar(Subasta s, UUID ganador, BigDecimal precio, UUID responsable, String notas) {
        if (op.actualizar("subasta.adjudicar", ganador, precio, s.id()) != 1) {
            throw new ReglaNegocioException("La subasta ya no está activa.");
        }
        op.registrarHistorial(s.id(), responsable, EstadoSubasta.ACTIVE, EstadoSubasta.COMPLETED, notas);
    }

    /** Envía {@code ending_soon} una sola vez por usuario y subasta. */
    public void avisarPorTerminar(UUID idSubasta, String titulo, UUID vendedor) {
        for (UUID usuario : participantes(op, idSubasta)) {
            if (!usuario.equals(vendedor)
                    && op.contar("notificacion.contarDeTipo", usuario, idSubasta, TipoNotificacion.ENDING_SOON.codigo()) == 0) {
                op.notificar(usuario, idSubasta, TipoNotificacion.ENDING_SOON,
                        "«" + titulo + "» termina en menos de " + MINUTOS_AVISO_FIN + " minutos.");
            }
        }
    }

    /** Avisa al vendedor, al ganador y a los demás participantes; y anuncia el cierre a todos. */
    void notificarCierre(Subasta s, EstadoSubasta resultado, UUID ganador, String nombreGanador, BigDecimal precio) {
        String titulo = "«" + s.titulo() + "»";
        String resumen = switch (resultado) {
            case COMPLETED -> "Terminó " + titulo + ": ganó " + nombreGanador + " con " + Valores.dinero(precio) + ".";
            case ENDED_RESERVE_NOT_MET -> "Terminó " + titulo + " sin venta: no se alcanzó el precio de reserva.";
            default -> "Terminó " + titulo + " sin pujas.";
        };
        op.notificar(s.idVendedor(), s.id(), TipoNotificacion.AUCTION_CLOSED, resumen);
        if (ganador != null) {
            op.notificar(ganador, s.id(), TipoNotificacion.WON,
                    "¡Ganaste " + titulo + " por " + Valores.dinero(precio) + "! Completa el pago en «Pagos».");
        }
        for (UUID usuario : participantes(op, s.id())) {
            if (!usuario.equals(ganador) && !usuario.equals(s.idVendedor())) {
                op.notificar(usuario, s.id(), TipoNotificacion.AUCTION_CLOSED, resumen);
            }
        }
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("auction_id", s.id());
        datos.put("title", s.titulo());
        datos.put("status", resultado.codigo());
        datos.put("winner", nombreGanador);
        datos.put("amount", precio);
        op.difundir(TipoEvento.SUBASTA_CERRADA, resumen, datos);
    }

    /** @return quienes pujaron o siguen la subasta, sin repetir */
    static Set<UUID> participantes(Operacion op, UUID idSubasta) {
        Set<UUID> usuarios = new LinkedHashSet<>();
        op.filas("puja.postores", idSubasta).forEach(f -> usuarios.add(Valores.uuid(f.get("bidder_id"))));
        op.filas("seguimiento.seguidores", idSubasta).forEach(f -> usuarios.add(Valores.uuid(f.get("user_id"))));
        return usuarios;
    }
}
