package subastas.servidor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.core.DBComponentFactory;

/**
 * Deja lista la base de datos al arrancar el servidor, usando SOLO DBComponent:
 *
 * <ol>
 *   <li>Si la base no existe, se conecta a {@code postgres} y ejecuta el {@code CREATE DATABASE}
 *       del script.</li>
 *   <li>Si faltan las tablas, ejecuta el resto del script (extensión, 10 tablas e índices) en una
 *       transacción: o se crea todo o nada.</li>
 *   <li>Si no hay categorías, carga {@code datos_iniciales.sql}.</li>
 *   <li>Carga las consultas con nombre de {@code queries_subastas.json}.</li>
 * </ol>
 */
public final class InicializadorBD {

    static final String SCRIPT_MODELO = "subastas_tiempo_real.sql";
    static final String SCRIPT_DATOS = "datos_iniciales.sql";
    static final String CONSULTAS = "queries_subastas.json";

    /** Tablas definidas en el script; si falta alguna se ejecuta el script. */
    static final Set<String> TABLAS = Set.of("users", "categories", "auctions", "auction_images", "bids",
            "autobids", "watchlist", "notifications", "payments_transactions", "auction_status_history");

    private final ConfiguracionServidor config;
    private final Consumer<String> registro;

    public InicializadorBD(ConfiguracionServidor config, Consumer<String> registro) {
        this.config = config;
        this.registro = registro;
    }

    /** @return el componente conectado y con las consultas cargadas (quien lo recibe lo cierra) */
    public DBComponent preparar() {
        DBComponent bd = DBComponentFactory.create();
        try {
            conectarCreandoSiFalta(bd);
            crearTablasSiFaltan(bd);
            cargarDatosIniciales(bd);
            bd.loadNamedQueries(archivo(CONSULTAS));
            registro.accept("Consultas con nombre cargadas: " + bd.getNamedQueryNames().size());
            return bd;
        } catch (RuntimeException e) {
            bd.close();
            throw e;
        }
    }

    private void conectarCreandoSiFalta(DBComponent bd) {
        try {
            bd.connect(config.conexion());
            registro.accept("Conectado a " + config);
        } catch (ConnectionException e) {
            registro.accept("No se pudo abrir «" + config.nombreBd() + "»; se intentará crearla.");
            crearBaseDeDatos();
            bd.connect(config.conexion());
            registro.accept("Base de datos creada y conectada: " + config);
        }
    }

    private void crearBaseDeDatos() {
        String crear = leerScript(SCRIPT_MODELO).stream()
                .filter(ScriptSql::esCreacionDeBase)
                .findFirst()
                .map(sentencia -> ScriptSql.conNombreDeBase(sentencia, config.nombreBd()))
                .orElse("CREATE DATABASE " + config.nombreBd());
        try (DBComponent administrador = DBComponentFactory.create()) {
            administrador.connect(config.conexionA("postgres"));
            administrador.executeUpdate(crear);   // fuera de transacción, como exige PostgreSQL
        }
    }

    private void crearTablasSiFaltan(DBComponent bd) {
        Set<String> existentes = bd.listTables().stream().map(String::toLowerCase).collect(Collectors.toSet());
        if (existentes.containsAll(TABLAS)) {
            registro.accept("Modelo de datos ya existente (" + TABLAS.size() + " tablas).");
            return;
        }
        List<String> sentencias = leerScript(SCRIPT_MODELO).stream()
                .filter(sentencia -> !ScriptSql.esCreacionDeBase(sentencia))
                .toList();
        bd.executeInTransaction(ops -> {
            sentencias.forEach(ops::execute);
            return null;
        });
        registro.accept("Script " + SCRIPT_MODELO + " ejecutado: " + sentencias.size() + " sentencias.");
    }

    private void cargarDatosIniciales(DBComponent bd) {
        Object categorias = bd.executeQuery("SELECT COUNT(*) FROM categories").getValue(0, 0);
        if (((Number) categorias).longValue() > 0) {
            return;
        }
        List<String> sentencias = leerScript(SCRIPT_DATOS);
        bd.executeInTransaction(ops -> {
            sentencias.forEach(ops::execute);
            return null;
        });
        registro.accept("Datos iniciales cargados (categorías).");
    }

    private List<String> leerScript(String nombre) {
        try {
            return ScriptSql.sentencias(Files.readString(archivo(nombre), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + archivo(nombre) + ": " + e.getMessage(), e);
        }
    }

    private Path archivo(String nombre) {
        Path ruta = config.carpetaConfig().resolve(nombre);
        if (!Files.isRegularFile(ruta)) {
            throw new IllegalStateException("No se encontró " + ruta.toAbsolutePath()
                    + ". Ejecuta el servidor desde la carpeta servidor-subastas o define SUBASTAS_CONFIG.");
        }
        return ruta;
    }
}
