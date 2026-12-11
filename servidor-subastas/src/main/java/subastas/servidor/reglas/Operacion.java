package subastas.servidor.reglas;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;

import subastas.contrato.EventoServidor;
import subastas.contrato.TipoEvento;

/**
 * Contexto de UNA operación de negocio que corre dentro de una transacción de DBComponent.
 *
 * <ul>
 *   <li>Ejecuta las consultas con nombre de {@code queries_subastas.json} (nunca SQL suelto).</li>
 *   <li>Fija la hora de la operación ({@link #ahora()}), la misma para todo lo que se guarda.</li>
 *   <li>Acumula los eventos en tiempo real: se envían solo si la transacción se confirma, así
 *       nunca se anuncia una puja que luego se deshizo.</li>
 * </ul>
 */
public final class Operacion {

    /** Evento a enviar después del commit; {@code destinatario == null} significa «a todos». */
    public record EventoPendiente(UUID destinatario, EventoServidor evento) {
    }

    private final QueryOperations bd;
    private final LocalDateTime ahora;
    private final List<EventoPendiente> eventos = new ArrayList<>();

    public Operacion(QueryOperations bd, LocalDateTime ahora) {
        this.bd = bd;
        this.ahora = ahora;
    }

    public LocalDateTime ahora() {
        return ahora;
    }

    public List<EventoPendiente> eventosPendientes() {
        return List.copyOf(eventos);
    }

    // ------------------------------------------------------------------ Consultas

    /** @return todas las filas como mapas columna → valor */
    public List<Map<String, Object>> filas(String consulta, Object... parametros) {
        QueryResult resultado = bd.executeNamedQuery(consulta, parametros);
        List<Map<String, Object>> filas = new ArrayList<>(resultado.getRowCount());
        for (int i = 0; i < resultado.getRowCount(); i++) {
            Map<String, Object> fila = new LinkedHashMap<>();
            for (int c = 0; c < resultado.getColumnCount(); c++) {
                fila.put(resultado.columnNames().get(c), resultado.getValue(i, c));
            }
            filas.add(fila);
        }
        return filas;
    }

    /** @return la primera fila, o {@code null} si la consulta no devolvió nada */
    public Map<String, Object> fila(String consulta, Object... parametros) {
        List<Map<String, Object>> filas = filas(consulta, parametros);
        return filas.isEmpty() ? null : filas.get(0);
    }

    /** @return el número que devuelve una consulta {@code SELECT COUNT(*)} */
    public long contar(String consulta, Object... parametros) {
        return Valores.entero(bd.executeNamedQuery(consulta, parametros).getValue(0, 0));
    }

    /** Ejecuta un {@code INSERT ... RETURNING id} y devuelve el UUID generado por PostgreSQL. */
    public UUID insertar(String consulta, Object... parametros) {
        return Valores.uuid(bd.executeNamedQuery(consulta, parametros).getValue(0, 0));
    }

    /** @return filas afectadas por un INSERT / UPDATE / DELETE */
    public int actualizar(String consulta, Object... parametros) {
        return bd.executeNamedUpdate(consulta, parametros);
    }

    // ------------------------------------------------------------------ Efectos comunes

    /** Anuncia un evento a todos los clientes (tras el commit). */
    public void difundir(TipoEvento tipo, String mensaje, Map<String, Object> datos) {
        eventos.add(new EventoPendiente(null, new EventoServidor(tipo, mensaje, Valores.filaJson(datos))));
    }

    /**
     * Guarda una notificación en la tabla {@code notifications} y, tras el commit, se la envía
     * en tiempo real a su destinatario si está conectado.
     */
    public void notificar(UUID usuario, UUID subasta, TipoNotificacion tipo, String mensaje) {
        actualizar("notificacion.insertar", usuario, subasta, tipo.codigo(), mensaje, ahora);
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("type", tipo.codigo());
        datos.put("auction_id", subasta);
        eventos.add(new EventoPendiente(usuario,
                new EventoServidor(TipoEvento.NOTIFICACION, mensaje, Valores.filaJson(datos))));
    }

    /** Cambia el estado de la subasta y lo deja registrado en {@code auction_status_history}. */
    public void cambiarEstado(Subasta subasta, EstadoSubasta nuevo, UUID responsable, String notas) {
        int filas = actualizar("subasta.cambiarEstado", nuevo.codigo(), subasta.id(), subasta.estado().codigo());
        if (filas != 1) {
            throw new ReglaNegocioException("La subasta cambió de estado mientras se procesaba; inténtalo de nuevo.");
        }
        registrarHistorial(subasta.id(), responsable, subasta.estado(), nuevo, notas);
    }

    /** Inserta una fila en {@code auction_status_history}. */
    public void registrarHistorial(UUID subasta, UUID responsable, EstadoSubasta anterior, EstadoSubasta nuevo,
            String notas) {
        actualizar("historial.insertar", subasta, responsable,
                anterior == null ? null : anterior.codigo(), nuevo.codigo(), notas, ahora);
    }
}
