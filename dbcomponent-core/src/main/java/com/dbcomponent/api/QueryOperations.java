package com.dbcomponent.api;

import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.api.exception.NamedQueryException;
import com.dbcomponent.api.exception.QueryExecutionException;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Set;

/**
 * Ejecución de consultas SQL y de consultas nombradas (requisitos RF-03 y RF-04).
 *
 * <p>Todas las consultas se ejecutan internamente con {@code PreparedStatement}: los valores de
 * {@code params} se enlazan a los marcadores {@code ?} en orden y <b>nunca</b> se concatenan al SQL,
 * por lo que no hay riesgo de inyección SQL a través de los parámetros.</p>
 *
 * <p>Los resultados se devuelven como {@link QueryResult}, una copia en memoria: el componente
 * cierra todos los recursos JDBC antes de devolver el control.</p>
 */
public interface QueryOperations {

    /**
     * Ejecuta una consulta que devuelve filas (normalmente {@code SELECT}).
     *
     * @param sql    sentencia SQL con marcadores {@code ?}
     * @param params valores para los marcadores, en orden
     * @return filas obtenidas
     * @throws ConnectionException     si no hay conexión activa
     * @throws QueryExecutionException si la sentencia es inválida, no devuelve filas o el número de
     *                                 parámetros no coincide
     */
    QueryResult executeQuery(String sql, Object... params);

    /**
     * Ejecuta una sentencia de modificación ({@code INSERT}, {@code UPDATE}, {@code DELETE}) o DDL.
     *
     * @param sql    sentencia SQL con marcadores {@code ?}
     * @param params valores para los marcadores, en orden
     * @return número de filas afectadas (0 para DDL)
     * @throws ConnectionException     si no hay conexión activa
     * @throws QueryExecutionException si la sentencia falla
     */
    int executeUpdate(String sql, Object... params);

    /**
     * Ejecuta cualquier sentencia sin saber de antemano si devuelve filas o no.
     * Útil para aplicaciones que ejecutan SQL escrito por el usuario.
     *
     * @param sql    sentencia SQL con marcadores {@code ?}
     * @param params valores para los marcadores, en orden
     * @return filas ({@link QueryResult#isResultSet()} = {@code true}) o número de filas afectadas
     * @throws ConnectionException     si no hay conexión activa
     * @throws QueryExecutionException si la sentencia falla
     */
    QueryResult execute(String sql, Object... params);

    /**
     * Carga un archivo de consultas nombradas ({@code Queries.json}) y sustituye las cargadas antes.
     * No requiere conexión.
     *
     * @param file ruta del archivo JSON
     * @throws NamedQueryException si el archivo no existe o su contenido no es válido
     */
    void loadNamedQueries(Path file);

    /**
     * Igual que {@link #loadNamedQueries(Path)} pero leyendo de un flujo (p. ej. un recurso del
     * classpath de la aplicación). El flujo no se cierra.
     *
     * @param in flujo con el contenido JSON
     * @throws NamedQueryException si el contenido no es válido
     */
    void loadNamedQueries(InputStream in);

    /**
     * @return nombres de las consultas cargadas, en el orden del archivo (vacío si no hay ninguna)
     */
    Set<String> getNamedQueryNames();

    /**
     * Indica cuántos parámetros ({@code ?}) espera una consulta nombrada, sin revelar su SQL.
     *
     * @param name nombre de la consulta
     * @return número de marcadores {@code ?}
     * @throws NamedQueryException si no existe una consulta con ese nombre
     */
    int getNamedQueryParameterCount(String name);

    /**
     * Ejecuta una consulta nombrada que devuelve filas.
     *
     * @param name   nombre de la consulta en {@code Queries.json}
     * @param params valores para sus marcadores {@code ?}
     * @return filas obtenidas
     * @throws NamedQueryException     si no existe una consulta con ese nombre
     * @throws QueryExecutionException si la ejecución falla
     */
    QueryResult executeNamedQuery(String name, Object... params);

    /**
     * Ejecuta una consulta nombrada de modificación.
     *
     * @param name   nombre de la consulta en {@code Queries.json}
     * @param params valores para sus marcadores {@code ?}
     * @return número de filas afectadas
     * @throws NamedQueryException     si no existe una consulta con ese nombre
     * @throws QueryExecutionException si la ejecución falla
     */
    int executeNamedUpdate(String name, Object... params);

    /**
     * Ejecuta una consulta nombrada de cualquier tipo (equivalente a {@link #execute}).
     *
     * @param name   nombre de la consulta en {@code Queries.json}
     * @param params valores para sus marcadores {@code ?}
     * @return filas o número de filas afectadas
     * @throws NamedQueryException     si no existe una consulta con ese nombre
     * @throws QueryExecutionException si la ejecución falla
     */
    QueryResult executeNamed(String name, Object... params);
}
