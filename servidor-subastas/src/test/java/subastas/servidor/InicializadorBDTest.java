package subastas.servidor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;

import org.junit.jupiter.api.Test;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.core.DBComponentFactory;

/** El servidor crea la base, ejecuta el script y carga los datos iniciales por sí solo. */
class InicializadorBDTest {

    private static final String BD_NUEVA = "subastas_prueba_creacion";

    @Test
    void creaLaBaseYElModeloDesdeCeroYEsIdempotente() {
        ConfiguracionServidor config = EntornoPrueba.configuracion(BD_NUEVA);
        try (DBComponent admin = DBComponentFactory.create()) {
            admin.connect(config.conexionA("postgres"));
            admin.executeUpdate("DROP DATABASE IF EXISTS " + BD_NUEVA);
        }

        try (DBComponent bd = new InicializadorBD(config, m -> { }).preparar()) {
            assertTrue(new HashSet<>(bd.listTables()).containsAll(InicializadorBD.TABLAS));
            assertEquals(17L, ((Number) bd.executeQuery("SELECT COUNT(*) FROM categories").getValue(0, 0)).longValue());
            assertTrue(bd.getNamedQueryNames().contains("puja.insertar"));
        }
        try (DBComponent otraVez = new InicializadorBD(config, m -> { }).preparar()) {
            assertEquals(17L, ((Number) otraVez.executeQuery("SELECT COUNT(*) FROM categories").getValue(0, 0)).longValue(),
                    "arrancar de nuevo no duplica nada");
        }
    }
}
