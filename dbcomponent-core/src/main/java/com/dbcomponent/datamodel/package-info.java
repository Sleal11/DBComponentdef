/**
 * Carga e interpretación del modelo de datos YAML (uso interno).
 *
 * <p>Se separan tres responsabilidades:</p>
 * <ol>
 *   <li><b>Lectura</b>: {@link com.dbcomponent.datamodel.ModelDocument} refleja literalmente la
 *       estructura del archivo y Jackson YAML lo rellena.</li>
 *   <li><b>Interpretación</b>: {@link com.dbcomponent.datamodel.DataModelLoader} lo convierte en
 *       los objetos públicos e inmutables de {@code com.dbcomponent.api.model}.</li>
 *   <li><b>Validación</b>: {@link com.dbcomponent.datamodel.DataModelValidator} comprueba la
 *       coherencia del modelo y acumula todos los errores.</li>
 * </ol>
 */
package com.dbcomponent.datamodel;
