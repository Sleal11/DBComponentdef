package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import subastas.contrato.DatosSubasta;
import subastas.contrato.TipoEvento;

/** Publicar, cancelar, listar y consultar subastas (tablas {@code auctions} y {@code auction_images}). */
public final class ReglasSubastas {

    private static final Set<String> CONDICIONES = Set.of("new", "used", "refurbished");
    private static final int MAX_IMAGENES = 5;
    private static final int MAX_MINUTOS_PARA_INICIAR = 7 * 24 * 60;
    private static final int MAX_DURACION_MINUTOS = 30 * 24 * 60;

    private final Operacion op;

    public ReglasSubastas(Operacion op) {
        this.op = op;
    }

    public List<Map<String, Object>> categorias() {
        return op.filas("categoria.listar");
    }

    /** @param estado código de estado o {@code null} para todas */
    public List<Map<String, Object>> listar(String estado) {
        List<Map<String, Object>> filas;
        if (estado == null || estado.isBlank() || "all".equalsIgnoreCase(estado)) {
            filas = op.filas("subasta.listar");
        } else {
            filas = op.filas("subasta.listarPorEstado", EstadoSubasta.desdeCodigo(estado.trim()).codigo());
        }
        filas.forEach(this::agregarTiempoRestante);
        return filas;
    }

    public List<Map<String, Object>> seguidas(UUID usuario) {
        List<Map<String, Object>> filas = op.filas("subasta.listarSeguidas", usuario);
        filas.forEach(this::agregarTiempoRestante);
        return filas;
    }

    /**
     * Ficha completa de una subasta: datos, imágenes, pujas, historial de estados. El precio de
     * reserva NO se muestra (como en eBay): solo si existe y si ya se alcanzó.
     */
    public Map<String, Object> detalle(UUID idSubasta, UUID usuario) {
        Map<String, Object> f = op.fila("subasta.porId", idSubasta);
        if (f == null) {
            throw new ReglaNegocioException("No existe la subasta indicada.");
        }
        Subasta s = Subasta.cargar(op, idSubasta);
        f.remove("reserve_price");
        f.put("has_reserve", s.tieneReserva());
        f.put("reserve_met", s.reservaAlcanzada());
        f.put("min_next_bid", siguienteMinimo(op, s));
        f.put("time_left", tiempoRestanteTexto(s));
        f.put("autobid_count", op.contar("autopuja.contar", idSubasta));
        f.put("images", op.filas("imagen.porSubasta", idSubasta));
        f.put("bids", op.filas("puja.historial", idSubasta));
        f.put("status_history", op.filas("historial.porSubasta", idSubasta));
        if (usuario != null) {
            f.put("following", op.contar("seguimiento.existe", usuario, idSubasta) > 0);
            Map<String, Object> propia = op.fila("autopuja.dePostor", idSubasta, usuario);
            f.put("my_autobid_max", propia == null ? null : propia.get("max_amount"));
        }
        return f;
    }

    /** Publica la subasta como {@code scheduled}; si empieza ya, la activa en la misma transacción. */
    public UUID crear(UUID vendedor, DatosSubasta d) {
        String titulo = Valores.texto(d.titulo(), "el título", 3, 150);
        String descripcion = Valores.texto(d.descripcion(), "la descripción", 1, 2000);
        if (op.contar("categoria.existe", d.idCategoria()) == 0) {
            throw new ReglaNegocioException("La categoría indicada no existe.");
        }
        String condicion = d.condicion() == null ? "" : d.condicion().trim().toLowerCase();
        if (!CONDICIONES.contains(condicion)) {
            throw new ReglaNegocioException("La condición debe ser new, used o refurbished.");
        }
        BigDecimal inicial = Valores.montoPositivo(d.precioInicial(), "el precio inicial");
        BigDecimal incremento = Valores.montoPositivo(d.incrementoMinimo(), "el incremento mínimo");
        BigDecimal reserva = d.precioReserva() == null ? null : Valores.montoPositivo(d.precioReserva(), "el precio de reserva");
        BigDecimal compraYa = d.precioCompraYa() == null ? null : Valores.montoPositivo(d.precioCompraYa(), "el precio de «Comprar ya»");
        if (reserva != null && reserva.compareTo(inicial) < 0) {
            throw new ReglaNegocioException("El precio de reserva no puede ser menor que el precio inicial.");
        }
        if (compraYa != null && compraYa.compareTo(inicial) < 0) {
            throw new ReglaNegocioException("El precio de «Comprar ya» no puede ser menor que el precio inicial.");
        }
        if (compraYa != null && reserva != null && compraYa.compareTo(reserva) < 0) {
            throw new ReglaNegocioException("El precio de «Comprar ya» no puede ser menor que el de reserva.");
        }
        if (d.minutosParaIniciar() < 0 || d.minutosParaIniciar() > MAX_MINUTOS_PARA_INICIAR) {
            throw new ReglaNegocioException("La subasta debe empezar dentro de los próximos 7 días.");
        }
        if (d.duracionMinutos() < 1 || d.duracionMinutos() > MAX_DURACION_MINUTOS) {
            throw new ReglaNegocioException("La duración debe estar entre 1 minuto y 30 días.");
        }
        if (d.imagenes().size() > MAX_IMAGENES) {
            throw new ReglaNegocioException("Se admiten como máximo " + MAX_IMAGENES + " imágenes.");
        }
        for (String url : d.imagenes()) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                throw new ReglaNegocioException("Las imágenes deben ser direcciones http(s): " + url);
            }
        }
        LocalDateTime inicio = op.ahora().plusMinutes(d.minutosParaIniciar());
        LocalDateTime fin = inicio.plusMinutes(d.duracionMinutos());

        UUID id = op.insertar("subasta.insertar", vendedor, d.idCategoria(), titulo, descripcion, condicion,
                inicial, reserva, compraYa, incremento, inicial, inicio, fin, EstadoSubasta.SCHEDULED.codigo(),
                op.ahora());
        for (int i = 0; i < d.imagenes().size(); i++) {
            op.actualizar("imagen.insertar", id, d.imagenes().get(i), i + 1);
        }
        op.registrarHistorial(id, vendedor, null, EstadoSubasta.SCHEDULED, "Subasta publicada");

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("auction_id", id);
        datos.put("title", titulo);
        datos.put("starts_at", inicio);
        op.difundir(TipoEvento.SUBASTA_CREADA, "Nueva subasta: «" + titulo + "»", datos);
        if (d.minutosParaIniciar() == 0) {
            new ReglasCierre(op).activar(id);
        }
        return id;
    }

    /** Solo el vendedor, y solo si nadie ha pujado todavía. */
    public void cancelar(UUID usuario, UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        if (!s.idVendedor().equals(usuario)) {
            throw new ReglaNegocioException("Solo el vendedor puede cancelar su subasta.");
        }
        if (s.estado() != EstadoSubasta.SCHEDULED && s.estado() != EstadoSubasta.ACTIVE) {
            throw new ReglaNegocioException("La subasta ya terminó; no se puede cancelar.");
        }
        if (op.fila("puja.ganadora", idSubasta) != null) {
            throw new ReglaNegocioException("No se puede cancelar una subasta que ya tiene pujas.");
        }
        op.cambiarEstado(s, EstadoSubasta.CANCELLED, usuario, "Cancelada por el vendedor");
        for (UUID seguidor : ReglasCierre.participantes(op, idSubasta)) {
            if (!seguidor.equals(usuario)) {
                op.notificar(seguidor, idSubasta, TipoNotificacion.AUCTION_CLOSED,
                        "El vendedor canceló la subasta «" + s.titulo() + "».");
            }
        }
        op.difundir(TipoEvento.SUBASTA_CANCELADA, "Se canceló «" + s.titulo() + "»",
                Map.of("auction_id", idSubasta, "title", s.titulo()));
    }

    /** @return la puja mínima aceptable ahora: el precio inicial o el actual más el incremento */
    static BigDecimal siguienteMinimo(Operacion op, Subasta s) {
        boolean hayPujas = op.fila("puja.ganadora", s.id()) != null;
        return hayPujas ? s.precioActual().add(s.incrementoMinimo()) : s.precioInicial();
    }

    /** @return «2h 05m 10s», «no ha empezado» o «terminada» */
    String tiempoRestanteTexto(Subasta s) {
        if (s.estado() == EstadoSubasta.SCHEDULED) {
            return "empieza en " + formato(Duration.between(op.ahora(), s.inicio()));
        }
        if (s.estado() != EstadoSubasta.ACTIVE) {
            return "terminada";
        }
        return formato(Duration.between(op.ahora(), s.fin()));
    }

    static String formato(Duration duracion) {
        long segundos = Math.max(0, duracion.getSeconds());
        long dias = segundos / 86_400;
        long horas = segundos % 86_400 / 3600;
        long minutos = segundos % 3600 / 60;
        long resto = segundos % 60;
        return dias > 0
                ? String.format("%dd %02dh %02dm", dias, horas, minutos)
                : String.format("%dh %02dm %02ds", horas, minutos, resto);
    }

    private void agregarTiempoRestante(Map<String, Object> fila) {
        String estado = (String) fila.get("status");
        LocalDateTime fin = Valores.fecha(fila.get("ends_at"));
        LocalDateTime inicio = Valores.fecha(fila.get("starts_at"));
        String texto;
        if (EstadoSubasta.SCHEDULED.codigo().equals(estado)) {
            texto = "empieza en " + formato(Duration.between(op.ahora(), inicio));
        } else if (EstadoSubasta.ACTIVE.codigo().equals(estado)) {
            texto = formato(Duration.between(op.ahora(), fin));
        } else {
            texto = "terminada";
        }
        fila.put("time_left", texto);
    }
}
