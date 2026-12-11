package subastas.cliente;

import java.util.List;
import java.util.Map;

/**
 * Traduce los nombres de columna de la base de datos (en inglés, tal como están en el script
 * SQL) y algunos valores a textos en español para la tabla del cliente.
 */
final class Etiquetas {

    private static final Map<String, String> COLUMNAS = Map.ofEntries(
            Map.entry("id", "Id"), Map.entry("title", "Título"), Map.entry("category", "Categoría"),
            Map.entry("seller", "Vendedor"), Map.entry("condition", "Condición"),
            Map.entry("current_price", "Precio actual"), Map.entry("buy_now_price", "Comprar ya"),
            Map.entry("min_increment", "Incremento"), Map.entry("status", "Estado"),
            Map.entry("starts_at", "Inicio"), Map.entry("ends_at", "Fin"), Map.entry("winner", "Ganador"),
            Map.entry("bid_count", "Pujas"), Map.entry("time_left", "Tiempo restante"),
            Map.entry("name", "Nombre"), Map.entry("parent_name", "Categoría padre"),
            Map.entry("username", "Usuario"), Map.entry("email", "Correo"), Map.entry("full_name", "Nombre completo"),
            Map.entry("balance", "Saldo"), Map.entry("rating_avg", "Calificación"), Map.entry("is_verified", "Verificado"),
            Map.entry("created_at", "Creado"), Map.entry("unread_notifications", "Notificaciones sin leer"),
            Map.entry("type", "Tipo"), Map.entry("message", "Mensaje"), Map.entry("is_read", "Leída"),
            Map.entry("auction", "Subasta"), Map.entry("transaction_reference", "Referencia"),
            Map.entry("payer", "Pagador"), Map.entry("amount", "Monto"), Map.entry("fee_amount", "Comisión"),
            Map.entry("seller_receives", "Recibe el vendedor"), Map.entry("payment_method", "Método"),
            Map.entry("transaction_status", "Estado del pago"), Map.entry("bidder", "Postor"),
            Map.entry("is_winning", "Ganadora"), Map.entry("final_price", "Precio final"),
            Map.entry("current_leader", "Va ganando"), Map.entry("seconds_left", "Segundos restantes"),
            Map.entry("you_are_winning", "Vas ganando"), Map.entry("auction_id", "Id subasta"),
            Map.entry("campo", "Campo"), Map.entry("valor", "Valor"));

    private static final Map<String, String> VALORES = Map.ofEntries(
            Map.entry("scheduled", "Programada"), Map.entry("active", "Activa"), Map.entry("draft", "Borrador"),
            Map.entry("ended_no_bids", "Terminó sin pujas"), Map.entry("ended_reserve_not_met", "Reserva no alcanzada"),
            Map.entry("completed", "Adjudicada"), Map.entry("cancelled", "Cancelada"),
            Map.entry("new", "Nuevo"), Map.entry("used", "Usado"), Map.entry("refurbished", "Reacondicionado"),
            Map.entry("outbid", "Te superaron"), Map.entry("won", "Ganaste"), Map.entry("ending_soon", "Por terminar"),
            Map.entry("auction_closed", "Subasta cerrada"), Map.entry("payment_update", "Pago"),
            Map.entry("system", "Sistema"));

    /** Columnas que no se muestran en las tablas (identificadores internos). */
    static final List<String> OCULTAS = List.of("seller_id", "category_id", "winner_id", "bidder_id", "auction_id");

    private Etiquetas() {
    }

    static String columna(String clave) {
        return COLUMNAS.getOrDefault(clave, clave);
    }

    static String valor(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof Boolean b) {
            return b ? "Sí" : "No";
        }
        String texto = valor.toString();
        if (texto.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?")) {
            return texto.replace('T', ' ');
        }
        return VALORES.getOrDefault(texto, texto);
    }
}
