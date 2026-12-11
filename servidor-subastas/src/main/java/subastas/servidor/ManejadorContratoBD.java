package subastas.servidor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.exception.DBComponentException;

import subastas.contrato.DatosSubasta;
import subastas.contrato.Respuesta;
import subastas.servidor.reglas.Operacion;
import subastas.servidor.reglas.PublicadorEventos;
import subastas.servidor.reglas.ReglaNegocioException;
import subastas.servidor.reglas.ReglasCierre;
import subastas.servidor.reglas.ReglasPagos;
import subastas.servidor.reglas.ReglasPujas;
import subastas.servidor.reglas.ReglasSeguimiento;
import subastas.servidor.reglas.ReglasSubastas;
import subastas.servidor.reglas.ReglasUsuarios;
import subastas.servidor.reglas.Valores;

/**
 * Punto único de acceso a la base de datos: cada operación del contrato se ejecuta aquí, en UNA
 * transacción de DBComponent, y se convierte en una {@link Respuesta}.
 *
 * <ul>
 *   <li>Los métodos son {@code synchronized}: DBComponent usa una conexión, y así dos pujas
 *       simultáneas nunca se mezclan (la segunda ve el precio que dejó la primera).</li>
 *   <li>Si una regla falla ({@link ReglaNegocioException}) se hace rollback y se responde el
 *       motivo; los eventos en tiempo real solo se publican tras el commit.</li>
 *   <li>La hora viene de un {@link Clock} inyectable: las pruebas controlan el tiempo.</li>
 * </ul>
 *
 * <p>Las reglas de cada área están en {@code subastas.servidor.reglas}; esta clase solo
 * orquesta.</p>
 */
public class ManejadorContratoBD {

    private final DBComponent bd;
    private final Clock reloj;
    private final PublicadorEventos publicador;
    private final Consumer<String> registro;

    public ManejadorContratoBD(DBComponent bd, Clock reloj, PublicadorEventos publicador, Consumer<String> registro) {
        this.bd = bd;
        this.reloj = reloj;
        this.publicador = publicador;
        this.registro = registro;
    }

    // ------------------------------------------------------------------ Usuarios

    public synchronized Respuesta registrarUsuario(String usuario, String correo, String clave, String nombre) {
        return ejecutar(op -> {
            UUID id = new ReglasUsuarios(op).registrar(usuario, correo, clave, nombre);
            return Respuesta.exito("Cuenta creada. Ya puedes iniciar sesión.", new ReglasUsuarios(op).perfil(id));
        });
    }

    public synchronized Respuesta iniciarSesion(String usuario, String clave) {
        return ejecutar(op -> {
            ReglasUsuarios usuarios = new ReglasUsuarios(op);
            Map<String, Object> perfil = usuarios.perfil(usuarios.autenticar(usuario, clave));
            return Respuesta.exito("Bienvenido, " + perfil.get("full_name") + ".", perfil);
        });
    }

    public synchronized Respuesta verPerfil(UUID usuario) {
        return ejecutar(op -> Respuesta.exito("Perfil", new ReglasUsuarios(op).perfil(usuario)));
    }

    public synchronized Respuesta recargarSaldo(UUID usuario, BigDecimal monto) {
        return ejecutar(op -> Respuesta.exito("Recarga realizada.", new ReglasUsuarios(op).recargar(usuario, monto)));
    }

    // ------------------------------------------------------------------ Catálogo y subastas

    public synchronized Respuesta listarCategorias() {
        return ejecutar(op -> lista("categoría(s)", new ReglasSubastas(op).categorias()));
    }

    public synchronized Respuesta listarSubastas(String estado) {
        return ejecutar(op -> lista("subasta(s)", new ReglasSubastas(op).listar(estado)));
    }

    public synchronized Respuesta verSubasta(String idSubasta, UUID usuario) {
        return ejecutar(op -> Respuesta.exito("Detalle de la subasta",
                new ReglasSubastas(op).detalle(Valores.idSubasta(idSubasta), usuario)));
    }

    public synchronized Respuesta crearSubasta(UUID vendedor, DatosSubasta datos) {
        return ejecutar(op -> {
            UUID id = new ReglasSubastas(op).crear(vendedor, datos);
            return Respuesta.exito("Subasta publicada.", new ReglasSubastas(op).detalle(id, vendedor));
        });
    }

    public synchronized Respuesta cancelarSubasta(UUID usuario, String idSubasta) {
        return ejecutar(op -> {
            new ReglasSubastas(op).cancelar(usuario, Valores.idSubasta(idSubasta));
            return Respuesta.exito("Subasta cancelada.");
        });
    }

    // ------------------------------------------------------------------ Pujas

    public synchronized Respuesta pujar(UUID usuario, String idSubasta, BigDecimal monto) {
        return ejecutar(op -> {
            UUID id = Valores.idSubasta(idSubasta);
            new ReglasPujas(op).pujar(usuario, id, monto);
            return resultadoPuja(op, id, usuario);
        });
    }

    public synchronized Respuesta comprarYa(UUID usuario, String idSubasta) {
        return ejecutar(op -> {
            UUID id = Valores.idSubasta(idSubasta);
            new ReglasPujas(op).comprarYa(usuario, id);
            return Respuesta.exito("¡Compra realizada! La subasta es tuya; completa el pago.",
                    new ReglasPujas(op).ganador(id));
        });
    }

    public synchronized Respuesta configurarPujaAutomatica(UUID usuario, String idSubasta, BigDecimal maximo) {
        return ejecutar(op -> {
            UUID id = Valores.idSubasta(idSubasta);
            new ReglasPujas(op).configurarAutomatica(usuario, id, maximo);
            return resultadoPuja(op, id, usuario);
        });
    }

    public synchronized Respuesta pujaMasAlta(String idSubasta) {
        return ejecutar(op -> {
            Map<String, Object> puja = new ReglasPujas(op).pujaMasAlta(Valores.idSubasta(idSubasta));
            return puja == null ? Respuesta.exito("La subasta todavía no tiene pujas.")
                    : Respuesta.exito("Puja más alta", puja);
        });
    }

    public synchronized Respuesta ganador(String idSubasta) {
        return ejecutar(op -> Respuesta.exito("Resultado", new ReglasPujas(op).ganador(Valores.idSubasta(idSubasta))));
    }

    public synchronized Respuesta tiempoRestante(String idSubasta) {
        return ejecutar(op -> Respuesta.exito("Tiempo restante",
                new ReglasPujas(op).tiempoRestante(Valores.idSubasta(idSubasta))));
    }

    // ------------------------------------------------------------------ Seguimiento y notificaciones

    public synchronized Respuesta seguirSubasta(UUID usuario, String idSubasta) {
        return ejecutar(op -> {
            new ReglasSeguimiento(op).seguir(usuario, Valores.idSubasta(idSubasta));
            return Respuesta.exito("Ahora sigues esta subasta.");
        });
    }

    public synchronized Respuesta dejarDeSeguir(UUID usuario, String idSubasta) {
        return ejecutar(op -> {
            new ReglasSeguimiento(op).dejarDeSeguir(usuario, Valores.idSubasta(idSubasta));
            return Respuesta.exito("Dejaste de seguir la subasta.");
        });
    }

    public synchronized Respuesta listarSeguidas(UUID usuario) {
        return ejecutar(op -> lista("subasta(s) seguida(s)", new ReglasSubastas(op).seguidas(usuario)));
    }

    public synchronized Respuesta listarNotificaciones(UUID usuario) {
        return ejecutar(op -> lista("notificación(es)", new ReglasSeguimiento(op).notificaciones(usuario)));
    }

    public synchronized Respuesta marcarNotificacionesLeidas(UUID usuario) {
        return ejecutar(op -> Respuesta.exito(new ReglasSeguimiento(op).marcarLeidas(usuario)
                + " notificación(es) marcada(s) como leída(s)."));
    }

    // ------------------------------------------------------------------ Pagos

    public synchronized Respuesta pagarSubasta(UUID usuario, String idSubasta) {
        return ejecutar(op -> Respuesta.exito("Pago completado.",
                new ReglasPagos(op).pagar(usuario, Valores.idSubasta(idSubasta))));
    }

    public synchronized Respuesta listarPagos(UUID usuario) {
        return ejecutar(op -> lista("pago(s)", new ReglasPagos(op).listar(usuario)));
    }

    // ------------------------------------------------------------------ Tareas por tiempo

    /**
     * Lo llama el planificador cada segundo: activa las programadas, avisa las que están por
     * terminar y cierra las vencidas. Cada subasta se procesa en su propia transacción.
     */
    public synchronized void procesarVencimientos() {
        LocalDateTime ahora = ahora();
        for (List<Object> fila : bd.executeNamedQuery("subasta.programadasParaIniciar", ahora).rows()) {
            ejecutar(op -> {
                new ReglasCierre(op).activar(Valores.uuid(fila.get(0)));
                return null;
            });
        }
        for (List<Object> fila : bd.executeNamedQuery("subasta.activasPorTerminar", ahora,
                ahora.plusMinutes(ReglasCierre.MINUTOS_AVISO_FIN)).rows()) {
            ejecutar(op -> {
                UUID id = Valores.uuid(fila.get(0));
                new ReglasCierre(op).avisarPorTerminar(id, (String) fila.get(1),
                        Valores.uuid(op.fila("subasta.porId", id).get("seller_id")));
                return null;
            });
        }
        for (List<Object> fila : bd.executeNamedQuery("subasta.activasVencidas", ahora).rows()) {
            ejecutar(op -> {
                new ReglasCierre(op).cerrar(Valores.uuid(fila.get(0)));
                return null;
            });
        }
    }

    // ------------------------------------------------------------------ Infraestructura

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj).truncatedTo(ChronoUnit.MILLIS);
    }

    /**
     * Ejecuta el trabajo en una transacción. Rollback y respuesta de error si algo falla; si se
     * confirma, publica los eventos acumulados.
     */
    private Respuesta ejecutar(Function<Operacion, Respuesta> trabajo) {
        Operacion[] operacion = new Operacion[1];
        try {
            Respuesta respuesta = bd.executeInTransaction(ops -> {
                operacion[0] = new Operacion(ops, ahora());
                return trabajo.apply(operacion[0]);
            });
            publicar(operacion[0].eventosPendientes());
            return respuesta == null ? null : convertirDatos(respuesta);
        } catch (ReglaNegocioException | IllegalArgumentException e) {
            return Respuesta.error(e.getMessage());
        } catch (DBComponentException e) {
            registro.accept("Error de base de datos: " + e.getMessage());
            return Respuesta.error("Error de base de datos: " + e.getMessage());
        }
    }

    private void publicar(List<Operacion.EventoPendiente> eventos) {
        for (Operacion.EventoPendiente pendiente : eventos) {
            if (pendiente.destinatario() == null) {
                publicador.difundir(pendiente.evento());
            } else {
                publicador.enviarA(pendiente.destinatario(), pendiente.evento());
            }
        }
    }

    /** UUID, fechas y decimales → valores que viajan bien en JSON. */
    private static Respuesta convertirDatos(Respuesta r) {
        return new Respuesta(r.ok(), r.mensaje(), Valores.filasJson(r.datos()), r.idSolicitud());
    }

    private static Respuesta lista(String nombre, List<Map<String, Object>> filas) {
        return Respuesta.exito(filas.size() + " " + nombre, filas);
    }

    private static Respuesta resultadoPuja(Operacion op, UUID idSubasta, UUID usuario) {
        Map<String, Object> resultado = new ReglasPujas(op).ganador(idSubasta);
        boolean gano = usuario.toString().equals(String.valueOf(
                Valores.aJson(op.fila("puja.ganadora", idSubasta).get("bidder_id"))));
        resultado.put("you_are_winning", gano);
        return Respuesta.exito(gano
                ? "Puja registrada: vas ganando con " + Valores.dinero(Valores.decimal(resultado.get("current_price"))) + "."
                : "Puja registrada, pero una puja automática te superó: va en "
                        + Valores.dinero(Valores.decimal(resultado.get("current_price"))) + ".", resultado);
    }
}
