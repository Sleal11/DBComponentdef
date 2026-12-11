package subastas.servidor;

import java.nio.file.Path;
import java.util.Map;

import com.dbcomponent.api.ConnectionConfig;

/**
 * Configuración del servidor, leída de variables de entorno (con valores por defecto para la
 * demo local):
 *
 * <pre>
 * SUBASTAS_PUERTO        puerto del socket           (5000)
 * SUBASTAS_BD_SERVIDOR   host de PostgreSQL          (localhost)
 * SUBASTAS_BD_PUERTO     puerto de PostgreSQL        (5432)
 * SUBASTAS_BD_NOMBRE     base de datos               (subastas_tiempo_real)
 * SUBASTAS_BD_USUARIO    usuario de PostgreSQL       (postgres)
 * SUBASTAS_BD_CLAVE      contraseña                  (postgres)
 * SUBASTAS_CONFIG        carpeta con el script SQL y las consultas (config)
 * </pre>
 */
public record ConfiguracionServidor(
        int puertoSocket,
        String hostBd,
        int puertoBd,
        String nombreBd,
        String usuarioBd,
        String claveBd,
        Path carpetaConfig) {

    public static final int PUERTO_PREDETERMINADO = 5000;
    public static final String BD_PREDETERMINADA = "subastas_tiempo_real";

    public ConfiguracionServidor {
        if (!nombreBd.matches("[a-z_][a-z0-9_]{0,62}")) {
            throw new IllegalArgumentException("Nombre de base de datos no válido: " + nombreBd
                    + " (solo minúsculas, números y «_»)");
        }
    }

    public static ConfiguracionServidor desdeEntorno() {
        return desde(System.getenv());
    }

    static ConfiguracionServidor desde(Map<String, String> entorno) {
        return new ConfiguracionServidor(
                Integer.parseInt(entorno.getOrDefault("SUBASTAS_PUERTO", String.valueOf(PUERTO_PREDETERMINADO))),
                entorno.getOrDefault("SUBASTAS_BD_SERVIDOR", "localhost"),
                Integer.parseInt(entorno.getOrDefault("SUBASTAS_BD_PUERTO", "5432")),
                entorno.getOrDefault("SUBASTAS_BD_NOMBRE", BD_PREDETERMINADA),
                entorno.getOrDefault("SUBASTAS_BD_USUARIO", "postgres"),
                entorno.getOrDefault("SUBASTAS_BD_CLAVE", "postgres"),
                Path.of(entorno.getOrDefault("SUBASTAS_CONFIG", "config")));
    }

    /** @return conexión de DBComponent a la base de la plataforma */
    public ConnectionConfig conexion() {
        return conexionA(nombreBd);
    }

    /** @return conexión de DBComponent a otra base del mismo servidor (p. ej. {@code postgres}) */
    public ConnectionConfig conexionA(String baseDeDatos) {
        return ConnectionConfig.builder("postgresql")
                .host(hostBd)
                .port(puertoBd)
                .database(baseDeDatos)
                .username(usuarioBd)
                .password(claveBd)
                .build();
    }

    public ConfiguracionServidor conPuertoSocket(int puerto) {
        return new ConfiguracionServidor(puerto, hostBd, puertoBd, nombreBd, usuarioBd, claveBd, carpetaConfig);
    }

    @Override
    public String toString() {
        return "postgresql://" + hostBd + ":" + puertoBd + "/" + nombreBd + " (usuario " + usuarioBd + ")";
    }
}
