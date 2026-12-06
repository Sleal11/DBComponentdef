/**
 * Adaptadores de gestores de bases de datos (módulo "Drivers o Adaptadores").
 *
 * <p>Aquí, y solo aquí, se concentran las diferencias entre gestores. Para incorporar un gestor
 * nuevo basta con crear una subclase de {@link com.dbcomponent.adapter.AbstractDatabaseAdapter} y
 * registrarla en un {@link com.dbcomponent.adapter.AdapterRegistry}; el resto del componente no
 * cambia.</p>
 */
package com.dbcomponent.adapter;
