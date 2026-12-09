# DBComponent — Verificación de requisitos

Análisis punto por punto del enunciado frente al proyecto entregado. Para cada requisito se indica
**dónde se cumple** (clase) y **cómo se ha comprobado** (prueba automática, captura o revisión).

Leyenda: ✅ cumplido y verificado · ⚠️ cumplido con una limitación que se explica.

Resultado global de las pruebas (`mvn clean install` con servidor PostgreSQL 16 configurado):
**112 pruebas, 0 fallos, 0 errores**; compilación sin avisos y Javadoc sin avisos.

| Módulo | Clase de prueba | Pruebas |
|--------|-----------------|--------:|
| core | `integration.PostgreSQLComponentTest` (hereda los casos comunes) | 36 |
| core | `integration.SQLiteComponentTest` (hereda los casos comunes) | 36 |
| core | `adapter.AdapterTest` | 10 |
| core | `query.NamedQueryLoaderTest` | 9 |
| core | `datamodel.DataModelLoaderTest` | 8 |
| core | `architecture.CoreArchitectureTest` | 5 |
| core | `api.ConnectionConfigTest` | 3 |
| gui | `ExampleResourcesTest`, `util.GuiUtilTest`, `ArchitectureTest` | 5 |

---

## 1. Descripción general

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Componente desarrollado desde cero en Java | ✅ | `dbcomponent-core/`, sin frameworks de acceso a datos (solo JDBC). |
| Genérico, desacoplado y reutilizable | ✅ | Ver apartado 2. Es un `.jar` independiente que cualquier aplicación puede usar. |
| No depende de un gestor específico | ✅ | El núcleo solo importa `java.sql`; drivers en alcance `runtime` (`CoreArchitectureTest.coreDoesNotDependOnConcreteJdbcDrivers`). |
| Conectar, consultar, transacciones, modelo, metadatos | ✅ | Apartados 4.1–4.7. |
| Aplicación Java con interfaz gráfica para demostrarlo | ✅ | `dbcomponent-gui/`, capturas en `docs/capturas/`. |
| El objetivo principal es el componente; la GUI es el medio | ✅ | Módulos Maven separados: la GUI es un consumidor más del jar. |

## 2. Principios fundamentales de diseño

| Principio | Estado | Dónde está en el código | Cómo se verifica |
|-----------|:------:|-------------------------|------------------|
| **Desacoplamiento** | ✅ | El núcleo no conoce la GUI (otro módulo Maven). La GUI solo usa `com.dbcomponent.api.*`. Ningún tipo público expone JDBC. | `CoreArchitectureTest.coreDoesNotDependOnAnyUserInterface`, `publicApiDependsOnlyOnItself`; `gui.ArchitectureTest.guiUsesOnlyThePublicContractOfTheComponent` (también prohíbe `java.sql` en la GUI). |
| **Genericidad** | ✅ | `ConnectionManager`, `QueryExecutor`, `TransactionManager` y `MetadataReader` no tienen ningún `if` por gestor. | `CoreArchitectureTest.onlyAdaptersKnowConcreteDatabases`; los mismos 36 casos pasan en ambos gestores. |
| **Polimorfismo** | ✅ | `ConnectionManager` llama a `adapter.openConnection()`; `MetadataReader` a `getMetadataSchema()` / `isSystemTable()`; `MainFrame` a `panel.onConnectionChanged()` / `onShown()`; captura de `DBComponentException` y sus subclases. | Pruebas de integración en ambos gestores; `AdapterTest.newDatabaseCanBeRegisteredWithoutChangingCore`. |
| **Interfaces** | ✅ | `DBComponent` + 5 sub-interfaces, `DatabaseAdapter`, `ConnectionProvider`, `TransactionCallback`. | Revisión de código; la GUI recibe interfaces en todos sus paneles. |
| **Herencia** | ✅ | `AbstractDatabaseAdapter` → `PostgreSQLAdapter`/`SQLiteAdapter` (*Template Method*); `DBComponent extends` 5 interfaces; excepciones; `AbstractDemoPanel` → 6 paneles; `ResultTableModel extends AbstractTableModel`; `AbstractDBComponentTest` → pruebas por gestor. | Revisión de código. |
| Presentes en el código, no solo en la documentación | ✅ | Las pruebas de arquitectura **fallan** si el desacoplamiento se rompe. | 5 + 1 pruebas de arquitectura. |

## 3. Gestores compatibles

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| PostgreSQL | ✅ | `PostgreSQLAdapter`; 36 pruebas ejecutadas contra PostgreSQL 16.15; captura `8-metadatos-postgresql.png`. |
| SQLite | ✅ | `SQLiteAdapter`; 36 pruebas en SQLite 3.54.1; capturas 1–6. |
| Comunicación mediante JDBC | ✅ | `java.sql.DriverManager`, `PreparedStatement`, `DatabaseMetaData`. |
| Incorporar otros gestores sin modificar el núcleo | ✅ | `AdapterRegistry.register()`; guía en `02-implementacion.md`; `AdapterTest.newDatabaseCanBeRegisteredWithoutChangingCore` registra un gestor nuevo desde fuera y se conecta. |
| Diferencias manejadas por adaptadores específicos | ✅ | URL, credenciales, `PRAGMA foreign_keys`, esquema, tablas internas, `stringtype`: todo en `adapter/`. |

## 4. Funcionalidades obligatorias

### 4.1 Conectar

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Establecer conexión | ✅ | `ConnectionOperations.connect`; `connectsAndDisconnects` (×2 gestores). |
| Parámetros de PostgreSQL (host, puerto, base, usuario, contraseña) | ✅ | `ConnectionConfig` + `PostgreSQLAdapter.validate/buildUrl`; `postgresqlBuildsUrlAndProperties`. |
| Parámetros de SQLite (ruta del archivo) | ✅ | `SQLiteAdapter`; `sqliteBuildsUrlAndIgnoresCredentials`. |
| Manejo de errores de conexión | ✅ | `ConnectionException` con mensaje claro y causa JDBC: gestor no soportado (`unsupportedDatabaseFails`), parámetros faltantes (`postgresqlRequiresHostDatabaseAndUser`, `sqliteRequiresPath`), servidor inaccesible (`postgresqlUnreachableServerFails`), contraseña incorrecta y carpeta inexistente (`failedConnectionReportsConnectionException` ×2), doble conexión (`connectingTwiceFails`), recuperación tras fallo (`reconnectAfterFailureWorks`), sin fugas si falla la configuración (`connectionIsClosedIfConfigurationFails`). |

### 4.2 Desconectar

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Cerrar correctamente y liberar recursos | ✅ | `ConnectionManager.disconnect`: rollback pendiente + `close()`, estado limpio aunque falle; idempotente (`disconnectIsIdempotent`); `DBComponent` es `AutoCloseable` (`closeDisconnects`); la GUI cierra al salir de la ventana. |

### 4.3 Query (privado)

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Mecanismo interno y privado | ✅ | `QueryExecutor.run(...)` es `private` (línea 80) y es el único punto con `PreparedStatement`; `StatementAction` también es privada; `QueryExecutor` no forma parte de la API pública. |
| Encapsulado: la aplicación no gestiona objetos JDBC | ✅ | Devuelve `QueryResult` (copia en memoria); `ResultSet` y `PreparedStatement` se cierran dentro con `try-with-resources`. La GUI no puede importar `java.sql` (`gui.ArchitectureTest`). |
| Parámetros seguros con `PreparedStatement` | ✅ | `setObject` en orden, nunca concatenación; `parametersPreventSqlInjection`; número de parámetros validado (`wrongParameterCountFailsClearly`). |

### 4.4 Named Query

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Consultas identificadas por nombre | ✅ | `executeNamedQuery`, `executeNamedUpdate`, `executeNamed`; `executesNamedQueries`. |
| Almacenadas en JSON externo (`Queries.json`) | ✅ | Formato exacto del enunciado; `dbcomponent-gui/src/main/resources/Queries.json` (14 consultas) y `dbcomponent-core/src/test/resources/Queries.json`. |
| Cargar el archivo, identificar y ejecutar con parámetros | ✅ | `loadNamedQueries(Path/InputStream)`; `ExampleResourcesTest.everyExampleQueryRuns` ejecuta las 14 consultas de ejemplo. |
| La aplicación no conoce el SQL | ✅ | La API no ofrece ningún método que devuelva el SQL; la GUI solo muestra nombres y nº de parámetros (captura `3-named-queries.png`). |
| Errores: archivo inexistente, JSON mal formado, nombre inexistente | ✅ | `missingFileFails`, `malformedJsonFails`, `rootMustBeObject`, `valuesMustBeNonEmptyText`, `duplicateNamesFail`, `unknownNamedQueryFails`, `namedQueriesRequireLoadedFile`. |

### 4.5 Transactions

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Agrupar varias operaciones | ✅ | Modo explícito y `executeInTransaction`; `callbackCommitsWhenEverythingSucceeds`. |
| COMMIT | ✅ | `explicitCommitPersistsChanges` (comprueba los datos tras desconectar y reconectar). |
| ROLLBACK cuando ocurre un error | ✅ | Automático: `callbackRollsBackWhenAnOperationFails` (error de BD), `callbackRollsBackOnApplicationException`; explícito: `explicitRollbackDiscardsChanges`, `rollbackAfterErrorInsideExplicitTransaction`. |
| Gestión correcta de conexiones y estados | ✅ | Estado tomado de `getAutoCommit()` (sin variables duplicadas); auto-commit restaurado siempre; `invalidTransactionStatesAreReported`, `disconnectRollsBackPendingTransaction`, `transactionRequiresConnection`; el bloque no puede cerrar la conexión (`callbackReceivesOnlyQueryOperations`). |

### 4.6 Load Data Model

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Cargar desde archivo externo YAML | ✅ | `loadDataModel(Path/InputStream)`; `interpretsValidModel`, `loadsThroughTheComponentWithoutConnection`. |
| Leer e interpretar la estructura definida | ✅ | Lectura (`ModelDocument`) → interpretación (`DataModelLoader`) → validación (`DataModelValidator`); se obtiene un `DataModel` inmutable. |
| Estructura definida en el diseño y documentada | ✅ | `02-implementacion.md` (formato y reglas) y Javadoc de `DataModelLoader`. |
| No asumir funcionalidades no solicitadas | ✅ | No se crean tablas ni se compara con la BD (decisión A2). |
| Errores | ✅ | `reportsAllValidationErrorsTogether` (11 errores a la vez), `detectsTyposInPropertyNames`, `detectsWrongValueTypes`, `malformedYamlFails`, `emptyOrMissingFileFails`. |

### 4.7 List Metadata

| Dato pedido | Estado | Método de `DatabaseMetaData` | Prueba |
|-------------|:------:|------------------------------|--------|
| Nombre del gestor | ✅ | `getDatabaseProductName` | `readsDatabaseInfo` (comprueba "PostgreSQL" / "SQLite") |
| Versión del gestor | ✅ | `getDatabaseProductVersion` | `readsDatabaseInfo` |
| Tablas existentes | ✅ | `getTables` | `listsOnlyUserTables` (excluye internas) |
| Columnas | ✅ | `getColumns` | `describesColumnsAndKeys`, `underscoreInNameIsNotAWildcard` |
| Tipos de datos | ✅ | `TYPE_NAME`, `COLUMN_SIZE` | `describesColumnsAndKeys` |
| Claves primarias | ✅ | `getPrimaryKeys` | `describesColumnsAndKeys` |
| Claves foráneas | ✅ | `getImportedKeys` | `describesColumnsAndKeys` |
| Visualizable / utilizable desde la aplicación | ✅ | Records públicos en `api.metadata` | Capturas `6-metadatos-sqlite.png`, `8-metadatos-postgresql.png` |

## 5. Gestión de archivos externos

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| `Queries.json`: consultas por nombre, reutilizables, recuperables por identificador | ✅ | Apartado 4.4. |
| `Model.yml`: definición del modelo, leído e interpretado, estructura consistente y documentada | ✅ | Apartado 4.6. |
| Lectura/validación/interpretación separadas de la conexión | ✅ | `NamedQueryLoader`, `NamedQueryRegistry` y `datamodel/` no usan JDBC ni la conexión: `CoreArchitectureTest.fileReadingIsSeparatedFromDatabaseAccess`. |

## 6. Arquitectura y organización

| Módulo recomendado | Estado | Ubicación |
|--------------------|:------:|-----------|
| Core | ✅ | `core/` (`DefaultDBComponent`, `DBComponentFactory`, `QueryOperationsView`) y `connection/` |
| Interfaces | ✅ | `api/` (+ `exception`, `metadata`, `model`) |
| Drivers o Adaptadores | ✅ | `adapter/` |
| Queries | ✅ | `query/` |
| Transactions | ✅ | `transaction/` |
| Metadata | ✅ | `metadata/` |
| DataModel | ✅ | `datamodel/` |
| GUI | ✅ | módulo `dbcomponent-gui` (`gui/`, `gui/panel/`, `gui/util/`) |
| Resources | ✅ | `dbcomponent-gui/src/main/resources`, `dbcomponent-core/src/test/resources` |
| Tests | ✅ | `src/test/java` en ambos módulos |
| No concentrar la lógica en una clase | ✅ | `DefaultDBComponent` solo delega (ninguna línea de JDBC); ninguna clase del núcleo supera las 200 líneas (incluido el Javadoc). |
| Estructura definida tras diseñar clases y relaciones | ✅ | `01-analisis-y-diseno.md` (diagramas actualizados al código final). |

## 7. Aplicación con interfaz gráfica

| Sección | Estado | Evidencia |
|---------|:------:|-----------|
| 1. Conexión (gestor, datos, conectar/cerrar) | ✅ | `ConnectionPanel`; capturas 1 y 7. |
| 2. Consultas (ejecutar SQL y ver resultados) | ✅ | `SqlQueryPanel`; captura 2. |
| 3. Named Queries (cargar y ejecutar `Queries.json`) | ✅ | `NamedQueryPanel` (ejemplo incluido o archivo propio); captura 3. |
| 4. Transacciones (demostrar COMMIT y ROLLBACK) | ✅ | `TransactionPanel` (explícito y automático, con historial); capturas 4a, 4b, 4c. |
| 5. Modelo de datos (cargar YAML) | ✅ | `DataModelPanel` (árbol + errores); captura 5. |
| 6. Metadatos (estructura de la BD) | ✅ | `MetadataPanel`; capturas 6 y 8. |
| Comunicación solo mediante métodos públicos | ✅ | `gui.ArchitectureTest`. |
| Swing con estructura organizada | ✅ | `DemoApplication` → `MainFrame` → `AbstractDemoPanel` → 6 paneles; utilidades en `gui/util`. |

Las capturas no son maquetas: se generaron ejecutando la aplicación real y recorriendo las seis
pestañas con ambos gestores (y de nuevo con el `.jar` ejecutable final).

## 8. Tecnologías

| Tecnología | Estado | Versión usada |
|------------|:------:|---------------|
| Java | ✅ | 17 (compilado con `--release 17`; probado con JDK 21) |
| JDBC | ✅ | `java.sql` |
| PostgreSQL | ✅ | Driver 42.7.15, probado con servidor 16.15 |
| SQLite | ✅ | sqlite-jdbc 3.54.1.0 |
| JSON | ✅ | Jackson 2.23.0 |
| YAML | ✅ | Jackson YAML 2.23.0 |
| Maven | ✅ | Proyecto multimódulo |
| Swing | ✅ | Incluido en el JDK |

## 9. Requisitos de calidad

| Requisito | Estado | Evidencia |
|-----------|:------:|-----------|
| Organizado, modular y reutilizable | ✅ | 11 paquetes con una responsabilidad cada uno; jar independiente. |
| Separación lógica / acceso a datos / GUI | ✅ | Módulos y pruebas de arquitectura. |
| Interfaces, herencia y polimorfismo | ✅ | Apartado 2. |
| Manejo de excepciones | ✅ | Jerarquía propia; mensajes en español con la causa original; nunca se pierde el error original (excepciones suprimidas); la GUI muestra todos los errores en diálogos. |
| Gestión de conexiones y recursos JDBC | ✅ | `try-with-resources` en todas las sentencias y `ResultSet`; cierre de la conexión en todos los caminos de error. |
| Consultas parametrizadas | ✅ | `parametersPreventSqlInjection`. |
| Compatibilidad PostgreSQL y SQLite | ✅ | Mismos 36 casos en ambos. |
| Ampliable a otros gestores | ✅ | `newDatabaseCanBeRegisteredWithoutChangingCore`. |
| Documentación de clases, interfaces y métodos | ✅ | Javadoc en español en todo el código público; `mvn javadoc:javadoc` sin avisos. |

## 10. Pruebas del componente

| Prueba pedida | PostgreSQL | SQLite | Pruebas |
|---------------|:----------:|:------:|---------|
| Conexión y desconexión | ✅ | ✅ | `connectsAndDisconnects`, `disconnectIsIdempotent`, `closeDisconnects` |
| Ejecución de consultas SQL | ✅ | ✅ | `insertsAndQueriesWithParameters`, `updateReturnsAffectedRows`, `genericExecuteDetectsKindOfStatement`, `nullValuesRoundTrip` |
| Carga y ejecución de `Queries.json` | ✅ | ✅ | `executesNamedQueries`, `everyExampleQueryRuns` (SQLite) + 9 pruebas del cargador |
| Ejecución de transacciones | ✅ | ✅ | `callbackCommitsWhenEverythingSucceeds` |
| COMMIT | ✅ | ✅ | `explicitCommitPersistsChanges` |
| ROLLBACK | ✅ | ✅ | `explicitRollbackDiscardsChanges`, `callbackRollsBack…` (×2), `rollbackAfterErrorInsideExplicitTransaction`, `disconnectRollsBackPendingTransaction` |
| Carga e interpretación de `Model.yml` | n/a | n/a | 8 pruebas de `DataModelLoaderTest` (no depende del gestor) |
| Obtención y visualización de metadatos | ✅ | ✅ | `readsDatabaseInfo`, `listsOnlyUserTables`, `describesColumnsAndKeys` + capturas |
| Manejo de errores y conexiones fallidas | ✅ | ✅ | `failedConnectionReportsConnectionException`, `invalidSqlThrowsQueryExecutionException`, `constraintsAreEnforced`, `unknownTableFails`, `queryWithoutConnectionFails`, … |
| Diferencias entre gestores consideradas | ✅ | ✅ | FK en SQLite (`constraintsAreEnforced`), error dentro de transacción (`rollbackAfterErrorInsideExplicitTransaction`), mayúsculas en PostgreSQL (`tableNamesAreMatchedIgnoringCase`) |

## 11. Metodología

| Paso | Estado | Evidencia |
|------|:------:|-----------|
| 1–3. Análisis, arquitectura, UML | ✅ | `01-analisis-y-diseno.md` + `docs/uml/` (commit "Etapa 1"). |
| 4–14. Interfaces → Maven → conexiones → consultas → transacciones → YAML → metadatos → GUI → integración → pruebas → documentación | ✅ | Un commit por etapa, en ese orden (`git log`). Cada etapa se explicó antes de implementarse y añadió sus pruebas. |

## 12. Indicaciones para el desarrollo

| Indicación | Estado | Cómo se cumplió |
|------------|:------:|-----------------|
| No desarrollar todo de una vez | ✅ | Un commit por etapa; los métodos de etapas futuras se marcaban como pendientes hasta implementarse. |
| Explicar cada etapa antes de implementarla | ✅ | `02-implementacion.md`, una sección por etapa (propósito → qué se hizo → verificación). |
| Justificar interfaces, herencia y polimorfismo | ✅ | `01-analisis-y-diseno.md` §6 y apartado 2 de este documento. |
| Evitar soluciones innecesariamente complejas | ✅ | Sin frameworks, sin *pool*, sin JPMS; patrones solo donde resuelven algo concreto. |
| Arquitectura coherente | ✅ | Los diagramas del diseño coinciden con el código final. |
| No inventar requisitos | ✅ | Los elementos añadidos están listados y justificados al final de `02-implementacion.md`. |
| Señalar ambigüedades y proponer alternativas | ✅ | 12 ambigüedades con alternativas (`01`, §2) y la decisión tomada (`02`). |
| Diferenciar requisitos confirmados de recomendaciones | ✅ | Marcas [C] / [R] / [PENDIENTE] en el diseño. |
| Compatibilidad entre módulos | ✅ | Compilación completa y 112 pruebas en un solo `mvn install`. |
| Componente reutilizable y desacoplado | ✅ | Apartado 2. |

---

## Cómo comprobar el desacoplamiento uno mismo

Que el proyecto esté desacoplado no depende de lo que diga este documento: se puede comprobar de
cuatro formas independientes.

### 1. Análisis del código compilado con `jdeps` (herramienta incluida en el JDK)

`jdeps` lee los `.class`, no el código fuente, así que detecta cualquier dependencia real.
Tras compilar (`.\mvnw.cmd clean install`), en PowerShell:

```powershell
# ¿Qué usa la GUI del componente, aparte de la API pública? Debe salir SOLO DBComponentFactory.
jdeps --multi-release 17 -verbose:class dbcomponent-gui\target\classes | Select-String -- "->" | Select-String -NotMatch -- "-> (java\.|javax\.|com\.dbcomponent\.gui|com\.dbcomponent\.api)"

# ¿Usa el núcleo Swing, AWT, JavaFX o clases de un driver concreto? No debe salir nada.
jdeps --multi-release 17 -verbose:package dbcomponent-core\target\classes | Select-String -- "-> (javax\.swing|java\.awt|javafx|org\.postgresql|org\.sqlite)"
```

Resultado obtenido:

| Comprobación | Resultado |
|--------------|-----------|
| Paquetes externos que usa el núcleo | Solo `java.*` (incluido `java.sql`) y Jackson. **Ni Swing/AWT ni clases de PostgreSQL/SQLite.** |
| Paquetes del componente que usa la GUI | `api`, `api.exception`, `api.metadata`, `api.model` y **una** clase de `core`: `DBComponentFactory`, solo desde `DemoApplication`. |
| La GUI usa `java.sql`, Jackson o drivers | **0** referencias. |

### 2. Pruebas de arquitectura (se ejecutan en cada `mvnw test`)

`CoreArchitectureTest` y `gui.ArchitectureTest` analizan los `import` **y** los nombres completos
escritos sin import (ignorando comentarios y textos). Para demostrar que funcionan se introdujeron a
propósito, en una copia del proyecto, cinco violaciones; **todas fueron detectadas**:

| Violación introducida | Mensaje de la prueba |
|-----------------------|----------------------|
| El núcleo muestra un diálogo con `javax.swing.JOptionPane` (sin import) | `ConnectionManager.java usa javax.swing.JOptionPane` |
| Un panel importa `java.sql.Connection` | `SqlQueryPanel.java usa java.sql.Connection` |
| La GUI usa `com.dbcomponent.query.NamedQueryRegistry` (sin import) | `NamedQueryPanel.java usa com.dbcomponent.query.NamedQueryRegistry` |
| `api.QueryResult` importa `connection.ConnectionManager` | `QueryResult.java usa com.dbcomponent.connection.ConnectionManager` |
| `MetadataReader` pregunta si el adaptador es `PostgreSQLAdapter` | `Clases fuera de 'adapter' que conocen un gestor concreto: [MetadataReader.java]` |

### 3. El componente existe sin la aplicación

En una copia del proyecto se **borró el módulo `dbcomponent-gui`** por completo: el componente
compila, genera `dbcomponent-core-1.0.0.jar` y pasa todas sus pruebas.

### 4. Otra aplicación lo usa sin GUI

El ejemplo de consola del [README](../README.md#usar-el-componente-desde-otra-aplicación) usa el
mismo jar sin ninguna interfaz gráfica (verificado: conecta, consulta, ejecuta Named Queries,
una transacción, carga el modelo y lee metadatos).

### Qué acoplamientos quedan (y por qué son correctos)

"Desacoplado" no significa "sin ninguna dependencia": significa que cada parte depende solo de
**contratos estables** y no de implementaciones.

| Dependencia que existe | Por qué es aceptable |
|------------------------|----------------------|
| La GUI depende del paquete `api` | Es el contrato público: cualquier aplicación necesita conocerlo para usar el componente. |
| `DemoApplication` conoce `DBComponentFactory` | Es la raíz de composición: **un único punto** crea el componente; el resto de la GUI solo ve interfaces. |
| El núcleo usa Jackson | Es un detalle interno (lectura de JSON/YAML): no aparece en la API pública (`publicApiDependsOnlyOnItself`). |
| El núcleo depende de `java.sql` | Es la API estándar JDBC exigida por el enunciado, no un gestor concreto. |
| `dbcomponent-core` trae ambos drivers en alcance `runtime` | Comodidad para el usuario del jar; el código no los importa (los adaptadores solo conocen el **nombre** de la clase del driver para comprobar que está disponible). |

## Limitaciones conocidas (decisiones conscientes)

| Limitación | Motivo / alternativa |
|------------|----------------------|
| ⚠️ Los resultados se cargan completos en memoria (`QueryResult`) | Es lo que permite cerrar el `ResultSet` dentro del componente y no exponer JDBC. Para tablas enormes conviene usar `WHERE`/`LIMIT`. |
| ⚠️ En PostgreSQL los metadatos se leen del esquema `public` | Es el esquema por defecto. Otro esquema requeriría un parámetro adicional, no solicitado. |
| ⚠️ Una instancia no debe usarse desde varios hilos a la vez | Una conexión JDBC no admite operaciones simultáneas; la GUI las ejecuta en un único hilo. Para concurrencia, una instancia por hilo. |
| ⚠️ `Model.yml` no se aplica a la base de datos | Decisión A2: el enunciado solo pide cargarlo e interpretarlo. El modelo interpretado (`DataModel`) permitiría añadirlo después. |
| ⚠️ El SQL de las Named Queries debe ser compatible con el gestor | El componente no traduce SQL entre dialectos (no fue pedido); el ejemplo usa SQL válido en ambos. |
| ⚠️ Las pruebas de PostgreSQL necesitan un servidor | Se omiten automáticamente si `DBCOMP_PG_HOST` no está definida; las de SQLite siempre se ejecutan. |
| ⚠️ SQLite informa algunos metadatos de forma distinta | Ver la tabla de diferencias en `02-implementacion.md`; el componente muestra lo que informa cada driver. |
