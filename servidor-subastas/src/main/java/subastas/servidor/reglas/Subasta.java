package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Una fila de la tabla {@code auctions} con sus tipos de Java (se lee con la consulta
 * {@code subasta.porId}).
 */
public record Subasta(
        UUID id,
        UUID idVendedor,
        String vendedor,
        String categoria,
        UUID idGanador,
        String ganador,
        String titulo,
        BigDecimal precioInicial,
        BigDecimal precioReserva,
        BigDecimal precioCompraYa,
        BigDecimal incrementoMinimo,
        BigDecimal precioActual,
        LocalDateTime inicio,
        LocalDateTime fin,
        EstadoSubasta estado) {

    /** @return la subasta; error de negocio si no existe */
    public static Subasta cargar(Operacion op, UUID id) {
        Map<String, Object> f = op.fila("subasta.porId", id);
        if (f == null) {
            throw new ReglaNegocioException("No existe la subasta indicada.");
        }
        return new Subasta(
                Valores.uuid(f.get("id")),
                Valores.uuid(f.get("seller_id")),
                (String) f.get("seller"),
                (String) f.get("category"),
                Valores.uuid(f.get("winner_id")),
                (String) f.get("winner"),
                (String) f.get("title"),
                Valores.decimal(f.get("starting_price")),
                Valores.decimal(f.get("reserve_price")),
                Valores.decimal(f.get("buy_now_price")),
                Valores.decimal(f.get("min_increment")),
                Valores.decimal(f.get("current_price")),
                Valores.fecha(f.get("starts_at")),
                Valores.fecha(f.get("ends_at")),
                EstadoSubasta.desdeCodigo((String) f.get("status")));
    }

    /** @return {@code true} si se puede pujar en este instante */
    public boolean admitePujas(LocalDateTime ahora) {
        return estado == EstadoSubasta.ACTIVE && ahora.isBefore(fin);
    }

    /** Lanza un error de negocio si en este instante no se puede pujar. */
    public void exigirActiva(LocalDateTime ahora) {
        if (estado == EstadoSubasta.SCHEDULED) {
            throw new ReglaNegocioException("La subasta «" + titulo + "» todavía no ha empezado.");
        }
        if (!admitePujas(ahora)) {
            throw new ReglaNegocioException("La subasta «" + titulo + "» ya terminó.");
        }
    }

    public boolean tieneReserva() {
        return precioReserva != null;
    }

    public boolean reservaAlcanzada() {
        return precioReserva == null || precioActual.compareTo(precioReserva) >= 0;
    }
}
