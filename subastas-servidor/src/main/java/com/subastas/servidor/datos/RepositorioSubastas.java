package com.subastas.servidor.datos;

import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Acceso a los datos de las subastas. Todas las sentencias son Named Queries de
 * {@code Queries.json} y todos los valores viajan como parámetros.
 *
 * <p>Cada método recibe las {@link QueryOperations} con las que debe trabajar: así el mismo código
 * sirve dentro de una transacción ({@code executeInTransaction}) o fuera de ella.</p>
 */
public final class RepositorioSubastas {

    /**
     * @param q      operaciones de consulta
     * @param nombre nombre exacto
     * @return el usuario, si existe
     */
    public Optional<Usuario> buscarUsuario(QueryOperations q, String nombre) {
        QueryResult r = q.executeNamedQuery("buscarUsuarioPorNombre", nombre);
        if (r.getRowCount() == 0) {
            return Optional.empty();
        }
        return Optional.of(new Usuario(Valores.largo(r, 0, "id"), Valores.texto(r, 0, "nombre")));
    }

    /**
     * @param q      operaciones (dentro de una transacción)
     * @param nombre nombre nuevo
     * @param ahora  fecha de alta (ms)
     * @return el usuario creado
     */
    public Usuario crearUsuario(QueryOperations q, String nombre, long ahora) {
        long id = siguienteId(q, "siguienteIdUsuario");
        q.executeNamedUpdate("insertarUsuario", id, nombre, ahora);
        return new Usuario(id, nombre);
    }

    /**
     * @param q          operaciones (dentro de una transacción)
     * @param vendedorId vendedor
     * @param datos      datos ya validados
     * @param inicio     fecha de publicación (ms)
     * @param cierre     fecha de cierre (ms)
     * @return id de la subasta creada
     */
    public long crearSubasta(QueryOperations q, long vendedorId, NuevaSubasta datos, long inicio, long cierre) {
        long id = siguienteId(q, "siguienteIdSubasta");
        String descripcion = datos.descripcion() == null || datos.descripcion().isBlank() ? null : datos.descripcion().strip();
        q.executeNamedUpdate("insertarSubasta", id, datos.titulo().strip(), descripcion, vendedorId,
                datos.precioInicial(), datos.incrementoMinimo(), inicio, cierre);
        return id;
    }

    /**
     * @param q operaciones
     * @return todas las subastas, de la más reciente a la más antigua
     */
    public List<ResumenSubasta> listar(QueryOperations q) {
        QueryResult r = q.executeNamedQuery("listarSubastas");
        List<ResumenSubasta> lista = new ArrayList<>(r.getRowCount());
        for (int i = 0; i < r.getRowCount(); i++) {
            lista.add(aResumen(r, i));
        }
        return lista;
    }

    /**
     * @param q  operaciones
     * @param id subasta
     * @return su resumen, si existe
     */
    public Optional<ResumenSubasta> resumen(QueryOperations q, long id) {
        QueryResult r = q.executeNamedQuery("resumenSubasta", id);
        return r.getRowCount() == 0 ? Optional.empty() : Optional.of(aResumen(r, 0));
    }

    /**
     * @param q  operaciones
     * @param id subasta
     * @return la fila de la subasta, si existe
     */
    public Optional<DatosSubasta> datos(QueryOperations q, long id) {
        QueryResult r = q.executeNamedQuery("datosSubasta", id);
        if (r.getRowCount() == 0) {
            return Optional.empty();
        }
        return Optional.of(new DatosSubasta(Valores.largo(r, 0, "id"), Valores.largo(r, 0, "vendedor_id"),
                Valores.texto(r, 0, "descripcion"), Valores.largo(r, 0, "precio_inicial"),
                Valores.largo(r, 0, "incremento_minimo"), Valores.largo(r, 0, "fecha_inicio"),
                Valores.largo(r, 0, "fecha_cierre"), EstadoSubasta.valueOf(Valores.texto(r, 0, "estado"))));
    }

    /**
     * @param q  operaciones
     * @param id subasta
     * @return sus pujas, de la más alta a la más baja
     */
    public List<Puja> pujas(QueryOperations q, long id) {
        QueryResult r = q.executeNamedQuery("pujasDeSubasta", id);
        List<Puja> lista = new ArrayList<>(r.getRowCount());
        for (int i = 0; i < r.getRowCount(); i++) {
            lista.add(new Puja(Valores.largo(r, i, "id"), Valores.largo(r, i, "subasta_id"),
                    Valores.texto(r, i, "postor"), Valores.largo(r, i, "monto"), Valores.largo(r, i, "fecha")));
        }
        return lista;
    }

    /**
     * @param q  operaciones
     * @param id subasta
     * @return la puja más alta, si hay alguna
     */
    public Optional<MejorPuja> mejorPuja(QueryOperations q, long id) {
        QueryResult r = q.executeNamedQuery("mejorPuja", id);
        if (r.getRowCount() == 0) {
            return Optional.empty();
        }
        return Optional.of(new MejorPuja(Valores.largo(r, 0, "usuario_id"), Valores.texto(r, 0, "postor"),
                Valores.largo(r, 0, "monto")));
    }

    /**
     * @param q  operaciones
     * @param id subasta
     * @return número de pujas
     */
    public int contarPujas(QueryOperations q, long id) {
        return (int) Valores.largo(q.executeNamedQuery("contarPujas", id), 0, "cantidad");
    }

    /**
     * @param q         operaciones (dentro de una transacción)
     * @param subastaId subasta
     * @param postor    quien puja
     * @param monto     centavos
     * @param fecha     ms
     * @return la puja registrada
     */
    public Puja insertarPuja(QueryOperations q, long subastaId, Usuario postor, long monto, long fecha) {
        long id = siguienteId(q, "siguienteIdPuja");
        q.executeNamedUpdate("insertarPuja", id, subastaId, postor.id(), monto, fecha);
        return new Puja(id, subastaId, postor.nombre(), monto, fecha);
    }

    /**
     * @param q     operaciones
     * @param ahora hora actual (ms)
     * @return ids de las subastas abiertas cuya fecha de cierre ya pasó
     */
    public List<Long> vencidas(QueryOperations q, long ahora) {
        QueryResult r = q.executeNamedQuery("subastasVencidas", ahora);
        List<Long> ids = new ArrayList<>(r.getRowCount());
        for (int i = 0; i < r.getRowCount(); i++) {
            ids.add(Valores.largo(r, i, "id"));
        }
        return ids;
    }

    /**
     * Cierra una subasta abierta.
     *
     * @param q         operaciones (dentro de una transacción)
     * @param id        subasta
     * @param ganadorId ganador, o {@code null} si nadie pujó
     * @return si se cerró (falso si ya estaba cerrada)
     */
    public boolean cerrar(QueryOperations q, long id, Long ganadorId) {
        int filas = ganadorId == null
                ? q.executeNamedUpdate("cerrarSubastaSinGanador", id)
                : q.executeNamedUpdate("cerrarSubastaConGanador", ganadorId, id);
        return filas == 1;
    }

    private static long siguienteId(QueryOperations q, String consulta) {
        return Valores.largo(q.executeNamedQuery(consulta), 0, "siguiente");
    }

    private static ResumenSubasta aResumen(QueryResult r, int i) {
        long precioInicial = Valores.largo(r, i, "precio_inicial");
        Long maximo = Valores.aLongONulo(r.getValue(i, "monto_maximo"));
        return new ResumenSubasta(Valores.largo(r, i, "id"), Valores.texto(r, i, "titulo"),
                Valores.texto(r, i, "vendedor"), precioInicial, Valores.largo(r, i, "incremento_minimo"),
                maximo == null ? precioInicial : maximo, (int) Valores.largo(r, i, "cantidad_pujas"),
                Valores.texto(r, i, "mejor_postor"), Valores.largo(r, i, "fecha_cierre"),
                EstadoSubasta.valueOf(Valores.texto(r, i, "estado")), Valores.texto(r, i, "ganador"));
    }
}
