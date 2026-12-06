/**
 * Ejecución de consultas (mecanismo privado) y consultas nombradas (uso interno).
 *
 * <ul>
 *   <li>{@link com.dbcomponent.query.QueryExecutor}: único lugar donde se crean
 *       {@code PreparedStatement}.</li>
 *   <li>{@link com.dbcomponent.query.NamedQueryLoader}: lectura y validación de {@code Queries.json}.</li>
 *   <li>{@link com.dbcomponent.query.NamedQueryRegistry}: almacenamiento y búsqueda por nombre.</li>
 * </ul>
 */
package com.dbcomponent.query;
