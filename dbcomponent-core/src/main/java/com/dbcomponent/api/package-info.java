/**
 * Contrato público del componente DBComponent.
 *
 * <p>Este paquete (y sus subpaquetes {@code exception}, {@code metadata} y {@code model}) es lo
 * <b>único</b> que una aplicación necesita conocer para usar el componente. Ningún tipo público de
 * este paquete expone objetos JDBC ({@code Connection}, {@code ResultSet}, {@code SQLException}):
 * la aplicación queda desacoplada tanto del gestor de base de datos como de la API JDBC.</p>
 *
 * <p>La interfaz principal es {@link com.dbcomponent.api.DBComponent}, que se compone por herencia
 * de cinco interfaces especializadas (una por responsabilidad).</p>
 */
package com.dbcomponent.api;
