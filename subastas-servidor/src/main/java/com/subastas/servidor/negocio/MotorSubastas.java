package com.subastas.servidor.negocio;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.exception.DBComponentException;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.datos.DatosSubasta;
import com.subastas.servidor.datos.MejorPuja;
import com.subastas.servidor.datos.RepositorioSubastas;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Reglas de negocio del simulacro de subastas. Es el único lugar del servidor que usa la base de
 * datos.
 *
 * <p><b>Concurrencia:</b> DBComponent trabaja con una sola conexión por instancia, y una transacción
 * pertenece a la conexión. Si dos clientes pujaran a la vez sobre la misma conexión, sus
 * transacciones se mezclarían. Por eso todo acceso a la base pasa por un único cerrojo
 * ({@link #cerrojo}): las operaciones se ejecutan de una en una y cada puja ve el estado real.</p>
 *
 * <p>Los avisos a los oyentes se envían <b>después</b> de confirmar la transacción y fuera del
 * cerrojo, para que un cliente lento no bloquee a los demás.</p>
 */
public final class MotorSubastas {

    private static final Pattern NOMBRE_VALIDO = Pattern.compile("[\\p{L}\\p{N}._-]{3,30}");

    private final DBComponent db;
    private final RepositorioSubastas repo = new RepositorioSubastas();
    private final Clock reloj;
    private final Object cerrojo = new Object();
    private final List<OyenteMotor> oyentes = new CopyOnWriteArrayList<>();

    /**
     * @param db    componente conectado y con el esquema preparado
     * @param reloj fuente de la hora (en las pruebas se usa un reloj controlado)
     */
    public MotorSubastas(DBComponent db, Clock reloj) {
        this.db = Objects.requireNonNull(db, "db");
        this.reloj = Objects.requireNonNull(reloj, "reloj");
    }

    /**
     * @param oyente recibirá los cambios
     */
    public void agregarOyente(OyenteMotor oyente) {
        oyentes.add(Objects.requireNonNull(oyente, "oyente"));
    }

    /**
     * @param oyente oyente a quitar
     */
    public void quitarOyente(OyenteMotor oyente) {
        oyentes.remove(oyente);
    }

    /**
     * @return hora del servidor (ms)
     */
    public long ahora() {
        return reloj.millis();
    }

    /**
     * Busca el usuario por nombre y lo crea si no existe.
     *
     * @param nombre nombre de usuario
     * @return el usuario
     */
    public Usuario iniciarSesion(String nombre) {
        String limpio = nombre == null ? "" : nombre.strip();
        if (!NOMBRE_VALIDO.matcher(limpio).matches()) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS,
                    "Nombre de usuario no válido: use de 3 a 30 letras, números, punto, guion o guion bajo.");
        }
        return conBase(() -> db.executeInTransaction(q ->
                repo.buscarUsuario(q, limpio).orElseGet(() -> repo.crearUsuario(q, limpio, ahora()))));
    }

    /**
     * @return todas las subastas
     */
    public List<ResumenSubasta> listar() {
        return conBase(() -> repo.listar(db));
    }

    /**
     * @param id subasta
     * @return detalle con pujas
     */
    public DetalleSubasta detalle(long id) {
        return conBase(() -> {
            DatosSubasta datos = existente(id);
            return new DetalleSubasta(repo.resumen(db, id).orElseThrow(), datos.descripcion(), datos.fechaInicio(),
                    repo.pujas(db, id));
        });
    }

    /**
     * @param vendedor usuario que publica
     * @param nueva    datos de la subasta
     * @return la subasta creada
     */
    public ResumenSubasta crear(Usuario vendedor, NuevaSubasta nueva) {
        Objects.requireNonNull(vendedor, "vendedor");
        if (nueva == null) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Faltan los datos de la subasta.");
        }
        nueva.validar();
        ResumenSubasta creada = conBase(() -> db.executeInTransaction(q -> {
            long inicio = ahora();
            long id = repo.crearSubasta(q, vendedor.id(), nueva, inicio, inicio + nueva.duracionSegundos() * 1000);
            return repo.resumen(q, id).orElseThrow();
        }));
        avisar(TipoEvento.SUBASTA_CREADA, creada);
        return creada;
    }

    /**
     * Registra una puja si cumple todas las reglas (dentro de una transacción: o se registra
     * completa o no se registra).
     *
     * @param postor    quien puja
     * @param subastaId subasta
     * @param monto     centavos
     * @return la puja registrada
     */
    public Puja pujar(Usuario postor, long subastaId, long monto) {
        Objects.requireNonNull(postor, "postor");
        if (monto <= 0 || monto > NuevaSubasta.MONTO_MAXIMO) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "El monto de la puja no es válido.");
        }
        ResumenSubasta[] despues = new ResumenSubasta[1];
        Puja puja = conBase(() -> db.executeInTransaction(q -> {
            DatosSubasta s = repo.datos(q, subastaId).orElseThrow(() -> noExiste(subastaId));
            long ahora = ahora();
            if (s.estado() == EstadoSubasta.CERRADA || ahora >= s.fechaCierre()) {
                throw new SubastaException(CodigoError.SUBASTA_CERRADA,
                        "La subasta #" + subastaId + " ya cerró: no admite más pujas.");
            }
            if (s.vendedorId() == postor.id()) {
                throw new SubastaException(CodigoError.PUJA_PROPIA, "No puede pujar en su propia subasta.");
            }
            Optional<MejorPuja> mejor = repo.mejorPuja(q, subastaId);
            if (mejor.isPresent() && mejor.get().usuarioId() == postor.id()) {
                throw new SubastaException(CodigoError.YA_VA_GANANDO,
                        "Ya tiene la puja más alta (" + Dinero.formatear(mejor.get().monto()) + ").");
            }
            long minimo = mejor.map(m -> m.monto() + s.incrementoMinimo()).orElse(s.precioInicial());
            if (monto < minimo) {
                throw new SubastaException(CodigoError.PUJA_INSUFICIENTE,
                        "La puja mínima es " + Dinero.formatear(minimo) + ".");
            }
            Puja registrada = repo.insertarPuja(q, subastaId, postor, monto, ahora);
            despues[0] = repo.resumen(q, subastaId).orElseThrow();
            return registrada;
        }));
        avisar(TipoEvento.NUEVA_PUJA, despues[0]);
        return puja;
    }

    /**
     * @param id subasta
     * @return la puja más alta
     */
    public OfertaMaxima montoMasAlto(long id) {
        return conBase(() -> {
            DatosSubasta s = existente(id);
            Optional<MejorPuja> mejor = repo.mejorPuja(db, id);
            return new OfertaMaxima(id, mejor.map(MejorPuja::monto).orElse(null),
                    mejor.map(MejorPuja::postor).orElse(null), repo.contarPujas(db, id), s.precioInicial());
        });
    }

    /**
     * @param id subasta
     * @return ganador (solo si está cerrada)
     */
    public ResultadoSubasta ganador(long id) {
        return conBase(() -> {
            DatosSubasta s = existente(id);
            if (s.estado() == EstadoSubasta.ABIERTA) {
                return new ResultadoSubasta(id, EstadoSubasta.ABIERTA, null, null);
            }
            ResumenSubasta r = repo.resumen(db, id).orElseThrow();
            return new ResultadoSubasta(id, EstadoSubasta.CERRADA, r.ganador(),
                    r.ganador() == null ? null : r.montoActual());
        });
    }

    /**
     * @param id subasta
     * @return cuándo cierra
     */
    public EstadoCierre cierre(long id) {
        return conBase(() -> {
            DatosSubasta s = existente(id);
            long ahora = ahora();
            return new EstadoCierre(id, s.fechaCierre(), ahora, s.estado() == EstadoSubasta.ABIERTA && ahora < s.fechaCierre());
        });
    }

    /**
     * Cierra las subastas cuya hora de cierre ya pasó y fija su ganador (la puja más alta).
     *
     * @return las subastas cerradas en esta llamada
     */
    public List<ResumenSubasta> cerrarVencidas() {
        List<ResumenSubasta> cerradas = conBase(() -> {
            List<ResumenSubasta> lista = new ArrayList<>();
            for (Long id : repo.vencidas(db, ahora())) {
                ResumenSubasta r = db.executeInTransaction(q -> {
                    Long ganador = repo.mejorPuja(q, id).map(MejorPuja::usuarioId).orElse(null);
                    return repo.cerrar(q, id, ganador) ? repo.resumen(q, id).orElseThrow() : null;
                });
                if (r != null) {
                    lista.add(r);
                }
            }
            return lista;
        });
        for (ResumenSubasta r : cerradas) {
            avisar(TipoEvento.SUBASTA_CERRADA, r);
        }
        return cerradas;
    }

    // ------------------------------------------------------------------------------------------

    private DatosSubasta existente(long id) {
        return repo.datos(db, id).orElseThrow(() -> noExiste(id));
    }

    private static SubastaException noExiste(long id) {
        return new SubastaException(CodigoError.SUBASTA_NO_EXISTE, "No existe la subasta #" + id + ".");
    }

    /** Ejecuta con el cerrojo de la base y traduce los errores del componente. */
    private <T> T conBase(Supplier<T> accion) {
        synchronized (cerrojo) {
            try {
                return accion.get();
            } catch (DBComponentException e) {
                throw new SubastaException(CodigoError.ERROR_SERVIDOR, "Error de base de datos: " + e.getMessage(), e);
            }
        }
    }

    private void avisar(TipoEvento tipo, ResumenSubasta subasta) {
        for (OyenteMotor oyente : oyentes) {
            try {
                oyente.cambio(tipo, subasta);
            } catch (RuntimeException e) {
                // Un oyente con problemas no debe impedir avisar a los demás.
            }
        }
    }
}
