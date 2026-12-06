package com.dbcomponent.api;

import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.DataModel;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * Carga e interpretación del modelo de datos en YAML ({@code Model.yml}, requisito RF-06).
 *
 * <p>La carga lee el archivo, valida su estructura y su coherencia interna, y devuelve un
 * {@link DataModel} inmutable. No requiere conexión y no modifica la base de datos.</p>
 */
public interface DataModelOperations {

    /**
     * @param file ruta del archivo YAML
     * @return modelo interpretado y validado
     * @throws DataModelException si el archivo no existe, no es YAML válido o el modelo es incoherente
     *                            ({@link DataModelException#getErrors()} contiene todos los errores)
     */
    DataModel loadDataModel(Path file);

    /**
     * @param in flujo con el contenido YAML (no se cierra)
     * @return modelo interpretado y validado
     * @throws DataModelException si el contenido no es válido
     */
    DataModel loadDataModel(InputStream in);
}
