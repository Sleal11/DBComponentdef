# DBComponent — Etapa 1: Análisis de requisitos y diseño arquitectónico

> **Estado:** diseño **aprobado e implementado**. Los diagramas de este documento se han
> actualizado para coincidir con el código final. Las ambigüedades marcadas como
> **[PENDIENTE]** se resolvieron tal como se resume en
> [02-implementacion.md](02-implementacion.md#decisiones-de-diseño-adoptadas), y la verificación
> requisito por requisito está en [03-verificacion-requisitos.md](03-verificacion-requisitos.md).

Convención usada en todo el documento:

| Marca | Significado |
|-------|-------------|
| **[C]** | Requisito **confirmado**: aparece explícitamente en el enunciado. |
| **[R]** | **Recomendación técnica**: decisión de diseño propuesta, no exigida por el enunciado. |
| **[PENDIENTE]** / **[RESUELTO]** | Ambigüedad del enunciado que requería una decisión, y la opción adoptada. |

---

## 1. Análisis de requisitos

### 1.1 Requisitos funcionales del componente

| ID | Requisito | Detalle confirmado |
|----|-----------|--------------------|
| RF-01 | **Conectar** [C] | Conexión a PostgreSQL y SQLite mediante JDBC, con los parámetros que requiera cada gestor. Manejo de errores de conexión. |
| RF-02 | **Desconectar** [C] | Cierre correcto de la conexión y liberación de recursos. |
| RF-03 | **Query (privado)** [C] | Mecanismo **interno y privado** de ejecución SQL. La aplicación no manipula objetos JDBC. Parámetros seguros con `PreparedStatement`. |
| RF-04 | **Named Query** [C] | Consultas identificadas por nombre, almacenadas en `Queries.json`. Cargar el archivo, recuperar por nombre y ejecutar con parámetros. La aplicación no conoce el SQL interno. |
| RF-05 | **Transacciones** [C] | Agrupar operaciones, `COMMIT`, `ROLLBACK` ante error, gestión correcta de conexiones y estados. |
| RF-06 | **Load Data Model** [C] | Leer e interpretar un modelo de datos desde `Model.yml`. Estructura a definir y documentar en el diseño. |
| RF-07 | **List Metadata** [C] | Con `DatabaseMetaData`: nombre y versión del gestor, tablas, columnas, tipos, claves primarias y foráneas. Información visualizable / utilizable desde la aplicación. |

### 1.2 Requisitos funcionales de la aplicación de demostración (GUI)

| ID | Sección | Detalle confirmado |
|----|---------|--------------------|
| RG-01 | Conexión [C] | Seleccionar gestor, introducir datos, conectar y desconectar. |
| RG-02 | Consultas [C] | Ejecutar SQL y visualizar resultados. |
| RG-03 | Named Queries [C] | Cargar y ejecutar consultas de `Queries.json`. |
| RG-04 | Transacciones [C] | Demostrar `COMMIT` y `ROLLBACK`. |
| RG-05 | Modelo de datos [C] | Cargar el archivo YAML. |
| RG-06 | Metadatos [C] | Mostrar la estructura de la base de datos. |
| RG-07 | Acceso [C] | La GUI usa **solo los métodos públicos** del componente, nunca sus implementaciones internas. |

### 1.3 Requisitos no funcionales

| ID | Requisito |
|----|-----------|
| RNF-01 | **Desacoplamiento** [C]: el componente no depende de la GUI ni de ningún sistema concreto. |
| RNF-02 | **Genericidad** [C]: soporta varios gestores sin modificar la lógica principal. |
| RNF-03 | **Polimorfismo, interfaces y herencia** [C] aplicados en el código, no solo en la documentación. |
| RNF-04 | **Extensibilidad** [C]: añadir un gestor nuevo sin modificar significativamente el núcleo; diferencias por gestor encapsuladas en adaptadores. |
| RNF-05 | **Manejo de excepciones** [C] adecuado. |
| RNF-06 | **Gestión de recursos JDBC** [C] (`Connection`, `PreparedStatement`, `ResultSet`). |
| RNF-07 | **Consultas parametrizadas** [C]. |
| RNF-08 | **Separación** [C] entre lectura/validación/interpretación de archivos y la lógica de conexión. |
| RNF-09 | **Documentación** [C] de clases, interfaces y métodos principales (Javadoc). |
| RNF-10 | **Pruebas** [C] de cada funcionalidad en ambos gestores (lista del apartado 10 del enunciado). |

### 1.4 Restricciones tecnológicas [C]

Java · JDBC · PostgreSQL · SQLite · JSON (`Queries.json`) · YAML (`Model.yml`) · Maven · Swing **o** JavaFX.

---

## 2. Ambigüedades detectadas y alternativas

### A1. "Query (Private)" frente a la sección GUI "Consultas"

El enunciado pide un mecanismo de consulta **privado**, pero también que la GUI
"permita ejecutar consultas SQL y visualizar los resultados".

| Alternativa | Descripción |
|-------------|-------------|
| **A1-a** [R] | El mecanismo privado es el **ejecutor interno** (`QueryExecutor`): todas las operaciones pasan por un único método `private` que crea el `PreparedStatement`, enlaza parámetros, lee el `ResultSet` y cierra los recursos. El componente expone métodos públicos de alto nivel (`executeQuery`, `executeUpdate`, `execute`) que **delegan** en él y devuelven objetos propios (`QueryResult`), nunca objetos JDBC. |
| A1-b | No exponer SQL libre: la GUI solo ejecuta Named Queries. Contradice RG-02. |

**Recomendación:** A1-a. Cumple ambos requisitos: lo privado es *cómo* se ejecuta (JDBC encapsulado), no *qué* se puede pedir.

### A2. Operaciones a realizar con `Model.yml` — **[RESUELTO: A2-a]**

El enunciado pide "leer e interpretar" el modelo "sin asumir funcionalidades no solicitadas".

| Alternativa | Alcance |
|-------------|---------|
| **A2-a** (mínimo confirmado) | Cargar → validar → construir un objeto `DataModel` que la GUI muestra (árbol de tablas/columnas/claves). |
| A2-b | A2-a + **comparar** el modelo con los metadatos reales de la BD conectada (qué tablas/columnas faltan o sobran). |
| A2-c | A2-a + **generar y ejecutar el DDL** (`CREATE TABLE ...`) en la BD conectada, adaptado a cada gestor. |

**Recomendación:** comenzar con **A2-a**, que es lo único confirmado. El diseño deja preparado un punto de extensión para A2-b o A2-c si se decide incorporarlas, pero no se implementarán sin confirmación. *(Nota: si se elige A2-c, la generación de DDL pasaría a ser responsabilidad del adaptador de cada gestor, porque los tipos difieren: `SERIAL` vs `INTEGER PRIMARY KEY AUTOINCREMENT`, etc.)*

### A3. Swing o JavaFX — **[RESUELTO: Swing]**

| | Swing [R] | JavaFX |
|-|-----------|--------|
| Dependencias | Incluido en el JDK | Requiere OpenJFX + plugin Maven |
| Configuración | Mínima | Mayor (módulos, runtime) |
| Aspecto | Más clásico | Más moderno, CSS |

**Recomendación:** Swing, por simplicidad y cero dependencias extra. La GUI es solo el vehículo de demostración.

### A4. Biblioteca para JSON y YAML

| Alternativa | |
|-------------|-|
| **Jackson** (`jackson-databind` + `jackson-dataformat-yaml`) [R] | Una sola familia de bibliotecas y el mismo mecanismo (mapeo a objetos Java) para ambos formatos. |
| Gson + SnakeYAML | Dos bibliotecas con APIs distintas. |

### A5. Versión de Java — **[RESUELTO: Java 17]**

**Recomendación:** Java **17** (LTS). Permite usar `record` para los objetos de datos inmutables (menos código repetitivo) y compila en cualquier JDK ≥ 17. Alternativa: Java 21 si todos los equipos del grupo lo tienen.

### A6. Excepciones comprobadas o no comprobadas

**Recomendación [R]:** jerarquía propia **no comprobada** (`DBComponentException extends RuntimeException`), documentada con `@throws`. Motivos:
- No filtra `SQLException` (tipo JDBC) a la aplicación → refuerza el desacoplamiento.
- Funciona con lambdas (`executeInTransaction`), donde las excepciones comprobadas son incómodas.
- La causa original (`SQLException`) se conserva como `cause` para diagnóstico.

### A7. Modelo de conexión

**Recomendación [R]:** **una conexión activa por instancia** de `DBComponent`. Un *pool* de conexiones no fue solicitado. Para trabajar con dos BD a la vez, se crean dos instancias.

### A8. Desconectar con una transacción abierta

**Recomendación [R]:** hacer `ROLLBACK` automático antes de cerrar (opción segura: nunca se confirma trabajo implícitamente). Alternativa: lanzar excepción y obligar a cerrar la transacción primero.

### A9. Formato de `Queries.json`

**Confirmado por el ejemplo del enunciado [C]:** objeto plano `"nombre": "SQL"` con parámetros posicionales `?`. No se añaden campos extra (descripción, tipos de parámetros) porque no fueron pedidos.

### A10. Portabilidad del SQL de las Named Queries entre gestores

Una misma consulta puede no ser válida en ambos gestores (diferencias de dialecto).

| Alternativa | |
|-------------|-|
| **A10-a** [R] | El componente carga **cualquier** archivo que se le indique; no impone uno por gestor. Se escribe SQL estándar en el ejemplo, y si hace falta la aplicación puede cargar un archivo distinto por gestor. |
| A10-b | El componente busca automáticamente `Queries.<gestor>.json`. Añade una regla no solicitada. |

### A11. Pruebas con PostgreSQL

SQLite no necesita servidor; PostgreSQL sí.

| Alternativa | |
|-------------|-|
| **A11-a** [R] | Datos de conexión por variables de entorno; si no hay servidor, las pruebas de PostgreSQL se **omiten** (no fallan) con `Assumptions` de JUnit 5. |
| A11-b | Testcontainers (levanta PostgreSQL en Docker automáticamente). Requiere Docker instalado. |

### A12. Cómo garantizar el desacoplamiento "en su totalidad" — **[RESUELTO: A12-a]**

| Alternativa | |
|-------------|-|
| **A12-a** [R] | **Proyecto Maven multimódulo**: `dbcomponent-core` (el componente, un `.jar` independiente) y `dbcomponent-gui` (depende del jar). El núcleo **no puede** importar nada de la GUI porque no la conoce. Además, una prueba automática verifica que la GUI solo usa el paquete `api`. |
| A12-b | A12-a + **módulos de Java (JPMS, `module-info.java`)** exportando solo los paquetes públicos: la GUI ni siquiera compila si intenta usar una clase interna. Más estricto, pero añade configuración (Jackson requiere `opens`, los drivers JDBC como módulos automáticos). |

**Recomendación:** A12-a. Da una separación física real (el componente es un jar reutilizable por cualquier otra aplicación) sin la complejidad de JPMS.

---

## 3. Arquitectura propuesta

### 3.1 Visión general

El componente sigue una arquitectura en capas con una **fachada** como único punto de entrada:

```
  Aplicación (GUI u otra)            ← conoce SOLO las interfaces del paquete api
        │
        ▼
  DBComponent (interfaz, fachada)    ← contrato público
        │  implementada por
        ▼
  DefaultDBComponent                 ← coordina, no contiene lógica JDBC
        │  delega en
        ├── ConnectionManager  ──► DatabaseAdapter (PostgreSQL | SQLite | futuro)
        ├── QueryExecutor + NamedQueryRegistry
        ├── TransactionManager
        ├── MetadataReader
        └── DataModelLoader + DataModelValidator
                    │
                    ▼
                  JDBC (java.sql)
```

### 3.2 Estructura de proyecto Maven [R]

```
DBComponentdef/
├── pom.xml                          (padre, packaging = pom)
├── dbcomponent-core/                ← EL COMPONENTE (jar reutilizable)
│   ├── pom.xml                      (JDBC drivers, Jackson, JUnit)
│   └── src/
│       ├── main/java/com/dbcomponent/...
│       ├── test/java/com/dbcomponent/...
│       └── test/resources/          (Queries.json y Model.yml de prueba)
├── dbcomponent-gui/                 ← APLICACIÓN DE DEMOSTRACIÓN
│   ├── pom.xml                      (depende de dbcomponent-core)
│   └── src/main/
│       ├── java/com/dbcomponent/gui/...
│       └── resources/               (Queries.json y Model.yml de ejemplo)
└── docs/
```

Los archivos `Queries.json` y `Model.yml` de ejemplo pertenecen a la **aplicación**, no al componente: el componente solo sabe leerlos. Esto es coherente con el desacoplamiento (otra aplicación traería sus propias consultas).

### 3.3 Paquetes y correspondencia con los módulos del enunciado

| Módulo del enunciado | Paquete propuesto | Contenido | Visibilidad para la app |
|----------------------|-------------------|-----------|-------------------------|
| Interfaces | `com.dbcomponent.api` | `DBComponent` y sus sub-interfaces, `TransactionCallback`, `ConnectionConfig`, `QueryResult`, `DatabaseDescriptor` | **Pública** |
| Interfaces | `com.dbcomponent.api.exception` | Jerarquía de excepciones | **Pública** |
| Metadata (DTOs) | `com.dbcomponent.api.metadata` | `DatabaseInfo`, `TableMetadata`, `ColumnMetadata`, `ForeignKeyMetadata` | **Pública** |
| DataModel (DTOs) | `com.dbcomponent.api.model` | `DataModel`, `TableDefinition`, `ColumnDefinition`, `ForeignKeyDefinition` | **Pública** |
| Core | `com.dbcomponent.core` | `DefaultDBComponent`, `DBComponentFactory` | Solo `DBComponentFactory` (para crear la instancia) |
| Core | `com.dbcomponent.connection` | `ConnectionProvider`, `ConnectionManager` | Interna |
| Drivers / Adaptadores | `com.dbcomponent.adapter` | `DatabaseAdapter`, `AbstractDatabaseAdapter`, `PostgreSQLAdapter`, `SQLiteAdapter`, `AdapterRegistry` | Punto de extensión (nuevos gestores) |
| Queries | `com.dbcomponent.query` | `QueryExecutor`, `ResultSetMapper`, `NamedQueryLoader`, `NamedQueryRegistry` | Interna |
| Transactions | `com.dbcomponent.transaction` | `TransactionManager` | Interna |
| Metadata | `com.dbcomponent.metadata` | `MetadataReader` | Interna |
| DataModel | `com.dbcomponent.datamodel` | `DataModelLoader`, `DataModelValidator` | Interna |
| GUI | `com.dbcomponent.gui`, `...gui.panel` | Ventana, paneles, modelos de tabla | (otro módulo Maven) |
| Resources | `src/main/resources` (GUI), `src/test/resources` (core) | `Queries.json`, `Model.yml` | — |
| Tests | `src/test/java` | Pruebas JUnit 5 | — |

### 3.4 Diagrama de paquetes y dependencias

Las flechas indican "depende de". **No hay ciclos**, y ninguna flecha sale del núcleo hacia la GUI.

```mermaid
flowchart TB
    subgraph GUI["dbcomponent-gui  (aplicación de demostración)"]
        direction TB
        g_main["gui<br/>DemoApplication · MainFrame"]
        g_panel["gui.panel<br/>6 paneles + ResultTableModel"]
    end

    subgraph CORE["dbcomponent-core  (componente reutilizable)"]
        direction TB
        api["api · api.exception<br/>api.metadata · api.model<br/><i>contratos públicos y DTOs</i>"]
        core["core<br/>DefaultDBComponent · DBComponentFactory"]
        conn["connection<br/>ConnectionProvider · ConnectionManager"]
        adapter["adapter<br/>DatabaseAdapter · PostgreSQL · SQLite"]
        query["query<br/>QueryExecutor · NamedQuery*"]
        tx["transaction<br/>TransactionManager"]
        meta["metadata<br/>MetadataReader"]
        dm["datamodel<br/>DataModelLoader · Validator"]
    end

    jdbc[("java.sql (JDBC)<br/>+ drivers PostgreSQL / SQLite")]
    jackson[("Jackson<br/>JSON + YAML")]

    g_main --> g_panel
    g_panel --> api
    g_main --> api
    g_main -. "solo para crear la instancia" .-> core

    core --> api
    core --> conn
    core --> query
    core --> tx
    core --> meta
    core --> dm
    conn --> adapter
    conn --> api
    adapter --> api
    query --> conn
    query --> api
    tx --> conn
    tx --> api
    meta --> conn
    meta --> api
    dm --> api

    adapter --> jdbc
    conn --> jdbc
    query --> jdbc
    tx --> jdbc
    meta --> jdbc
    query --> jackson
    dm --> jackson
```

---

## 4. Diagramas UML de clases

Para que sean legibles, el diagrama de clases se presenta dividido por módulo.
Notación: `<|..` implementa interfaz · `<|--` hereda · `*--` composición · `-->` asociación · `..>` dependencia/uso.

### 4.1 Contrato público (`api`): la fachada `DBComponent`

`DBComponent` se construye por **herencia de interfaces**: cada sub-interfaz agrupa una responsabilidad (principio de segregación de interfaces). Así, cada panel de la GUI puede recibir solo la interfaz que necesita.

```mermaid
classDiagram
    direction TB

    class ConnectionOperations {
        <<interface>>
        +getSupportedDatabases() List~DatabaseDescriptor~
        +connect(ConnectionConfig config) void
        +disconnect() void
        +isConnected() boolean
    }

    class QueryOperations {
        <<interface>>
        +executeQuery(String sql, Object... params) QueryResult
        +executeUpdate(String sql, Object... params) int
        +execute(String sql, Object... params) QueryResult
        +loadNamedQueries(Path file) void
        +loadNamedQueries(InputStream in) void
        +getNamedQueryNames() Set~String~
        +getNamedQueryParameterCount(String name) int
        +executeNamedQuery(String name, Object... params) QueryResult
        +executeNamedUpdate(String name, Object... params) int
        +executeNamed(String name, Object... params) QueryResult
    }

    class TransactionOperations {
        <<interface>>
        +beginTransaction() void
        +commit() void
        +rollback() void
        +isTransactionActive() boolean
        +executeInTransaction(TransactionCallback~T~ callback) T
    }

    class MetadataOperations {
        <<interface>>
        +getDatabaseInfo() DatabaseInfo
        +listTables() List~String~
        +describeTable(String table) TableMetadata
    }

    class DataModelOperations {
        <<interface>>
        +loadDataModel(Path file) DataModel
        +loadDataModel(InputStream in) DataModel
    }

    class DBComponent {
        <<interface>>
        +close() void
    }

    class AutoCloseable {
        <<interface>>
    }

    class TransactionCallback~T~ {
        <<interface funcional>>
        +doInTransaction(QueryOperations ops) T
    }

    class ConnectionConfig {
        <<final>>
        -String databaseType
        -String host
        -Integer port
        -String database
        -String username
        -String password
        -Map~String,String~ properties
        +builder(String databaseType)$ Builder
        +getters()
    }

    class DatabaseDescriptor {
        <<record>>
        +String id
        +String displayName
        +boolean fileBased
        +int defaultPort
    }

    class QueryResult {
        <<record>>
        +List~String~ columnNames
        +List~List~Object~~ rows
        +int updateCount
        +ofRows(List cols, List rows)$ QueryResult
        +ofUpdateCount(int n)$ QueryResult
        +isResultSet() boolean
        +getRowCount() int
        +getValue(int row, String column) Object
    }

    DBComponent --|> ConnectionOperations
    DBComponent --|> QueryOperations
    DBComponent --|> TransactionOperations
    DBComponent --|> MetadataOperations
    DBComponent --|> DataModelOperations
    DBComponent --|> AutoCloseable

    TransactionOperations ..> TransactionCallback : usa
    TransactionCallback ..> QueryOperations : recibe
    ConnectionOperations ..> ConnectionConfig : usa
    ConnectionOperations ..> DatabaseDescriptor : devuelve
    QueryOperations ..> QueryResult : devuelve
```

Puntos clave:
- **Ningún método público recibe ni devuelve tipos JDBC** (`Connection`, `ResultSet`, `SQLException`). Esto materializa RF-03 y RG-07.
- `QueryResult` es una copia en memoria del resultado: el `ResultSet` se cierra dentro del componente antes de devolver nada, por lo que la aplicación no puede provocar fugas de recursos.
- `TransactionCallback` recibe `QueryOperations` (no `DBComponent` completo): dentro de una transacción solo se permiten operaciones de consulta, no conectar/desconectar.
- `ConnectionConfig` usa el patrón **Builder** porque cada gestor necesita un subconjunto distinto de parámetros (SQLite: solo `database` = ruta del archivo; PostgreSQL: host, puerto, base, usuario, contraseña).

### 4.2 Núcleo, conexión y adaptadores de gestores

```mermaid
classDiagram
    direction TB

    class DBComponent {
        <<interface>>
    }

    class DBComponentFactory {
        <<final>>
        +create()$ DBComponent
        +create(AdapterRegistry registry)$ DBComponent
    }

    class DefaultDBComponent {
        -ConnectionManager connectionManager
        -QueryExecutor queryExecutor
        -NamedQueryRegistry namedQueries
        -NamedQueryLoader namedQueryLoader
        -TransactionManager transactionManager
        -QueryOperations transactionalView
        -MetadataReader metadataReader
        -DataModelLoader dataModelLoader
        +connect(ConnectionConfig config) void
        +disconnect() void
        +executeQuery(String sql, Object... params) QueryResult
        +executeNamedQuery(String name, Object... params) QueryResult
        +executeInTransaction(TransactionCallback~T~ cb) T
        +getDatabaseInfo() DatabaseInfo
        +loadDataModel(Path file) DataModel
        +...()
    }

    class ConnectionProvider {
        <<interface>>
        +getConnection() Connection
        +getActiveAdapter() DatabaseAdapter
        +isConnected() boolean
    }

    class ConnectionManager {
        -AdapterRegistry registry
        -Connection connection
        -DatabaseAdapter activeAdapter
        +getRegistry() AdapterRegistry
        +connect(ConnectionConfig config) void
        +disconnect() void
        +isConnected() boolean
        +getConnection() Connection
        +getActiveAdapter() DatabaseAdapter
    }

    class DatabaseAdapter {
        <<interface>>
        +getDescriptor() DatabaseDescriptor
        +openConnection(ConnectionConfig config) Connection
        +getMetadataSchema() String
        +isSystemTable(String tableName) boolean
    }

    class AbstractDatabaseAdapter {
        <<abstract>>
        +openConnection(ConnectionConfig config) Connection
        #validate(ConnectionConfig config)* void
        #getDriverClassName()* String
        #buildUrl(ConnectionConfig config)* String
        #buildProperties(ConnectionConfig config) Properties
        #configureConnection(Connection connection) void
        +getMetadataSchema() String
        +isSystemTable(String tableName) boolean
        #require(boolean ok, String message) void
    }

    class PostgreSQLAdapter {
        +getDescriptor() DatabaseDescriptor
        #validate(ConnectionConfig config) void
        #buildUrl(ConnectionConfig config) String
        +getMetadataSchema() String
    }

    class SQLiteAdapter {
        +getDescriptor() DatabaseDescriptor
        #validate(ConnectionConfig config) void
        #buildUrl(ConnectionConfig config) String
        #buildProperties(ConnectionConfig config) Properties
        #configureConnection(Connection connection) void
        +getMetadataSchema() String
        +isSystemTable(String tableName) boolean
    }

    class AdapterRegistry {
        -Map~String,DatabaseAdapter~ adapters
        +withDefaults()$ AdapterRegistry
        +register(DatabaseAdapter adapter) void
        +get(String databaseType) DatabaseAdapter
        +getDescriptors() List~DatabaseDescriptor~
    }

    class QueryOperationsView {
        <<final>>
        -QueryOperations target
    }
    class QueryOperations {
        <<interface>>
    }

    DefaultDBComponent ..|> DBComponent
    QueryOperationsView ..|> QueryOperations
    DefaultDBComponent *-- QueryOperationsView : vista para transacciones
    DBComponentFactory ..> DefaultDBComponent : crea
    DBComponentFactory ..> AdapterRegistry : usa
    DefaultDBComponent *-- ConnectionManager

    ConnectionManager ..|> ConnectionProvider
    ConnectionManager --> AdapterRegistry
    ConnectionManager --> DatabaseAdapter : adaptador activo

    AdapterRegistry o-- "1..*" DatabaseAdapter
    AbstractDatabaseAdapter ..|> DatabaseAdapter
    PostgreSQLAdapter --|> AbstractDatabaseAdapter
    SQLiteAdapter --|> AbstractDatabaseAdapter
```

Puntos clave:
- **`DatabaseAdapter` (interfaz) + polimorfismo:** `ConnectionManager` solo conoce la interfaz. Llama a `adapter.openConnection(config)` sin saber si es PostgreSQL o SQLite; la JVM despacha a la implementación concreta en tiempo de ejecución.
- **`AbstractDatabaseAdapter` (herencia + patrón Template Method):** `openConnection` es un algoritmo fijo y común — `validate → buildUrl → buildProperties → DriverManager.getConnection → configureConnection` — y las subclases solo redefinen los pasos que difieren. Se evita duplicar el código de apertura de conexión en cada gestor.
- **`AdapterRegistry`:** asocia un identificador (`"postgresql"`, `"sqlite"`) con su adaptador. Para añadir un gestor (p. ej. MySQL) basta crear `MySQLAdapter extends AbstractDatabaseAdapter` y registrarlo: **no se modifica ninguna clase del núcleo** (RNF-04). Se eligió un registro con `String` en lugar de un `enum` precisamente porque un `enum` obligaría a modificar el núcleo para cada gestor nuevo.
- **`ConnectionProvider`** (interfaz interna): los demás servicios (`QueryExecutor`, `TransactionManager`, `MetadataReader`) dependen de esta interfaz y no de la clase `ConnectionManager` (inversión de dependencias). Esto además permite probarlos por separado.
- **`DBComponentFactory`:** es la única clase no-`api` que la aplicación toca, y solo en un punto (el `main`). A partir de ahí todo se maneja como `DBComponent`.

### 4.3 Consultas (Query privado y Named Queries) y transacciones

```mermaid
classDiagram
    direction TB

    class ConnectionProvider {
        <<interface>>
    }

    class QueryExecutor {
        -ConnectionProvider connectionProvider
        -ResultSetMapper mapper
        +executeQuery(String sql, Object[] params) QueryResult
        +executeUpdate(String sql, Object[] params) int
        +execute(String sql, Object[] params) QueryResult
        -run(String sql, Object[] params, StatementAction~T~ action) T
        -bindParameters(PreparedStatement ps, Object[] params) void
    }

    class StatementAction~T~ {
        <<interface privada anidada>>
        +apply(PreparedStatement ps) T
    }

    class ResultSetMapper {
        <<package-private>>
        ~toQueryResult(ResultSet rs) QueryResult
        -toPlainValue(Object value)$ Object
    }

    class PlaceholderCounter {
        <<package-private>>
        ~count(String sql)$ int
    }

    class NamedQueryLoader {
        -ObjectMapper jsonMapper
        +load(Path file) Map~String,String~
        +load(InputStream in) Map~String,String~
        -validate(Map~String,String~ queries) void
    }

    class NamedQueryRegistry {
        -Map~String,String~ queries
        +replaceAll(Map~String,String~ queries) void
        +getSql(String name) String
        +getNames() Set~String~
        +getParameterCount(String name) int
        +contains(String name) boolean
    }

    class TransactionManager {
        -ConnectionProvider connectionProvider
        +begin() void
        +commit() void
        +rollback() void
        +isActive() boolean
        +execute(TransactionCallback~T~ cb, QueryOperations ops) T
    }

    class TransactionCallback~T~ {
        <<interface>>
    }

    class QueryResult {
        <<record>>
    }

    QueryExecutor --> ConnectionProvider
    QueryExecutor *-- ResultSetMapper
    QueryExecutor ..> StatementAction
    QueryExecutor ..> QueryResult : devuelve
    ResultSetMapper ..> QueryResult : crea
    NamedQueryLoader ..> NamedQueryRegistry : alimenta (vía DefaultDBComponent)
    NamedQueryRegistry ..> PlaceholderCounter : cuenta ?
    TransactionManager --> ConnectionProvider
    TransactionManager ..> TransactionCallback : ejecuta
```

**Cómo se cumple "Query (Private)" (RF-03):** todas las operaciones públicas de `QueryExecutor` convergen en un único método **`private run(...)`**, que es el único lugar del componente donde se crea un `PreparedStatement`:

```
run(sql, params, action):
    conn = connectionProvider.getConnection()        // falla si no hay conexión
    try (PreparedStatement ps = conn.prepareStatement(sql)) {
        bindParameters(ps, params)                   // ps.setObject(i, p) — nunca concatenación
        return action.apply(ps)                      // executeQuery / executeUpdate / execute
    } catch (SQLException e) {
        throw new QueryExecutionException(..., e)    // se traduce a excepción propia
    }                                                // try-with-resources cierra todo
```

Ventajas: un solo punto para la seguridad (parámetros siempre enlazados), el cierre de recursos y la traducción de errores.

**Named Queries (RF-04):** se separan la **lectura/validación** (`NamedQueryLoader`, sabe de JSON) del **almacenamiento/búsqueda** (`NamedQueryRegistry`, no sabe de JSON) y de la **ejecución** (`QueryExecutor`, no sabe de nombres). `DefaultDBComponent.executeNamedQuery(name, params)` simplemente hace `queryExecutor.executeQuery(namedQueries.getSql(name), params)`. Esto cumple RNF-08.

**Transacciones (RF-05):**
- El estado de la transacción **no se duplica** en una variable: la fuente de verdad es `connection.getAutoCommit()` (`false` = transacción activa). Así nunca puede haber un estado inconsistente.
- Dos estilos, ambos sobre la misma conexión que usa `QueryExecutor`:
  1. **Explícito** (para la demostración en GUI): `beginTransaction()` → operaciones → `commit()` o `rollback()`.
  2. **Plantilla con callback** (para uso programático seguro):
     ```
     execute(callback, ops):
         begin()
         try   { T r = callback.doInTransaction(ops); commit(); return r; }
         catch (RuntimeException e) { rollback(); throw e; }
         finally { restaurar autoCommit = true }
     ```
- `disconnect()` con transacción activa → `ROLLBACK` automático (ver A8).

### 4.4 Metadatos y modelo de datos

```mermaid
classDiagram
    direction TB

    class MetadataReader {
        -ConnectionProvider connectionProvider
        +getDatabaseInfo() DatabaseInfo
        +listTables() List~String~
        +describeTable(String table) TableMetadata
        -readColumns(DatabaseMetaData md, String schema, String table) List~ColumnMetadata~
        -readPrimaryKeys(DatabaseMetaData md, String schema, String table) List~String~
        -readForeignKeys(DatabaseMetaData md, String schema, String table) List~ForeignKeyMetadata~
    }

    class DatabaseInfo {
        <<record>>
        +String productName
        +String productVersion
        +String driverName
        +String driverVersion
    }

    class TableMetadata {
        <<record>>
        +String name
        +List~ColumnMetadata~ columns
        +List~String~ primaryKeyColumns
        +List~ForeignKeyMetadata~ foreignKeys
    }

    class ColumnMetadata {
        <<record>>
        +String name
        +String typeName
        +int size
        +boolean nullable
    }

    class ForeignKeyMetadata {
        <<record>>
        +String name
        +String column
        +String referencedTable
        +String referencedColumn
    }

    class DataModelLoader {
        -ObjectMapper mapper
        -DataModelValidator validator
        +load(Path file) DataModel
        +load(InputStream in) DataModel
        -read(InputStream in, String source) ModelDocument
        -interpret(ModelDocument doc)$ DataModel
    }

    class ModelDocument {
        <<package-private>>
        +String name
        +String version
        +List~TableDocument~ tables
    }

    class DataModelValidator {
        +validate(DataModel model, String source) void
    }

    class DataModel {
        <<record>>
        +String name
        +String version
        +List~TableDefinition~ tables
    }

    class TableDefinition {
        <<record>>
        +String name
        +List~ColumnDefinition~ columns
        +List~String~ primaryKey
        +List~ForeignKeyDefinition~ foreignKeys
    }

    class ColumnDefinition {
        <<record>>
        +String name
        +String type
        +Integer length
        +boolean nullable
    }

    class ForeignKeyDefinition {
        <<record>>
        +String column
        +String referencedTable
        +String referencedColumn
    }

    MetadataReader ..> DatabaseInfo : crea
    MetadataReader ..> TableMetadata : crea
    TableMetadata *-- "1..*" ColumnMetadata
    TableMetadata *-- "0..*" ForeignKeyMetadata

    DataModelLoader *-- DataModelValidator
    DataModelLoader ..> ModelDocument : 1. lectura
    DataModelLoader ..> DataModel : crea
    DataModelValidator ..> DataModel : valida
    DataModel *-- "1..*" TableDefinition
    TableDefinition *-- "1..*" ColumnDefinition
    TableDefinition *-- "0..*" ForeignKeyDefinition
```

Puntos clave:
- `MetadataReader` usa **exclusivamente** `DatabaseMetaData` (`getDatabaseProductName`, `getDatabaseProductVersion`, `getTables`, `getColumns`, `getPrimaryKeys`, `getImportedKeys`). Las diferencias entre gestores (esquema `public` en PostgreSQL vs. sin esquemas en SQLite; tablas internas `sqlite_*`) las resuelve **polimórficamente** el adaptador activo mediante `getMetadataSchema()` e `isSystemTable()`, sin `if (gestor == ...)` en `MetadataReader`.
- Los objetos de metadatos y de modelo son **paralelos pero distintos**: los metadatos describen lo que *existe* en la BD; el modelo describe lo que *se declara* en el YAML. Se mantienen separados para no mezclar responsabilidades, pero su forma similar facilitaría una comparación futura si se elige A2-b.
- Lectura (`DataModelLoader`: YAML → objetos) separada de validación semántica (`DataModelValidator`), como recomienda el enunciado (RNF-08).

### 4.5 Jerarquía de excepciones

```mermaid
classDiagram
    direction TB
    class RuntimeException
    class DBComponentException {
        +DBComponentException(String message)
        +DBComponentException(String message, Throwable cause)
    }
    class ConnectionException
    class QueryExecutionException
    class NamedQueryException
    class TransactionException
    class MetadataException
    class DataModelException {
        -List~String~ errors
        +getErrors() List~String~
    }

    DBComponentException --|> RuntimeException
    ConnectionException --|> DBComponentException
    QueryExecutionException --|> DBComponentException
    NamedQueryException --|> DBComponentException
    TransactionException --|> DBComponentException
    MetadataException --|> DBComponentException
    DataModelException --|> DBComponentException
```

- La aplicación puede capturar una excepción concreta o, de forma polimórfica, `DBComponentException` para todas.
- `ConnectionException` cubre: gestor no soportado, parámetros faltantes, servidor inaccesible, credenciales inválidas y "operación sin conexión activa".
- `NamedQueryException` cubre: archivo inexistente, JSON mal formado, nombre no encontrado.
- `DataModelException` acumula **todos** los errores de validación del YAML (no solo el primero), lo que facilita mostrarlos en la GUI.

### 4.6 Aplicación de demostración (GUI, Swing propuesto)

```mermaid
classDiagram
    direction TB

    class DemoApplication {
        +main(String[] args)$ void
    }

    class MainFrame {
        -JTabbedPane tabs
        -JLabel statusBar
        +MainFrame(DBComponent db)
    }

    class AbstractDemoPanel {
        <<abstract>>
        +getTitle()* String
        +onConnectionChanged(boolean connected) void
        +onShown() void
        #runTask(Callable~T~ task, Consumer~T~ onSuccess) void
        #showError(Throwable e) void
    }

    class BackgroundTasks {
        <<final>>
        +run(Callable task, Consumer ok, Consumer error)$ void
    }
    class ParameterParser {
        <<final>>
        +parse(String text)$ Object[]
    }
    class SqlScriptSplitter {
        <<final>>
        +split(String script)$ List~String~
    }

    class ConnectionPanel {
        +ConnectionPanel(ConnectionOperations ops, Runnable listener)
    }
    class SqlQueryPanel {
        +SqlQueryPanel(QueryOperations ops)
    }
    class NamedQueryPanel {
        +NamedQueryPanel(QueryOperations ops)
    }
    class TransactionPanel {
        +TransactionPanel(TransactionOperations tx, QueryOperations q)
    }
    class DataModelPanel {
        +DataModelPanel(DataModelOperations ops)
    }
    class MetadataPanel {
        +MetadataPanel(MetadataOperations ops)
    }

    class ResultTableModel {
        +setResult(QueryResult result) void
    }
    class AbstractTableModel {
        <<abstract>>
    }
    class JPanel

    DemoApplication ..> DBComponentFactory : crea DBComponent
    DemoApplication ..> MainFrame
    MainFrame *-- "6" AbstractDemoPanel
    AbstractDemoPanel --|> JPanel
    ConnectionPanel --|> AbstractDemoPanel
    SqlQueryPanel --|> AbstractDemoPanel
    NamedQueryPanel --|> AbstractDemoPanel
    TransactionPanel --|> AbstractDemoPanel
    DataModelPanel --|> AbstractDemoPanel
    MetadataPanel --|> AbstractDemoPanel
    SqlQueryPanel ..> ResultTableModel
    NamedQueryPanel ..> ResultTableModel
    TransactionPanel ..> ResultTableModel
    ResultTableModel --|> AbstractTableModel
    AbstractDemoPanel ..> BackgroundTasks
    SqlQueryPanel ..> ParameterParser
    NamedQueryPanel ..> ParameterParser
    TransactionPanel ..> SqlScriptSplitter
```

- `DemoApplication.main` es la **raíz de composición**: el único lugar que conoce `DBComponentFactory`. Los paneles reciben **interfaces**, nunca `DefaultDBComponent`.
- El combo de gestores de `ConnectionPanel` se llena con `getSupportedDatabases()`; si mañana se registra un gestor nuevo, aparece en la GUI **sin tocar la GUI**. `fileBased` decide si se muestran campos de servidor o un selector de archivo.
- `AbstractDemoPanel` centraliza el manejo de errores y la ejecución en segundo plano (`BackgroundTasks`, un único hilo porque una conexión JDBC no admite operaciones simultáneas), para no bloquear la interfaz durante operaciones de BD. `MainFrame` llama polimórficamente a `onConnectionChanged()` y `onShown()` de cada panel.

---

## 5. Diagramas de secuencia de los flujos principales

### 5.1 Conectar (polimorfismo en acción)

```mermaid
sequenceDiagram
    actor U as Usuario
    participant P as ConnectionPanel
    participant D as DBComponent<br/>(DefaultDBComponent)
    participant CM as ConnectionManager
    participant R as AdapterRegistry
    participant A as DatabaseAdapter<br/>(PostgreSQL o SQLite)
    participant DM as java.sql.DriverManager

    U->>P: elige gestor, rellena datos, "Conectar"
    P->>D: connect(config)
    D->>CM: connect(config)
    CM->>R: get(config.databaseType)
    R-->>CM: adapter
    CM->>A: openConnection(config)
    Note over A: Template Method:<br/>validate → buildUrl → buildProperties
    A->>DM: getConnection(url, props)
    DM-->>A: Connection
    Note over A: configureConnection(conn)<br/>(SQLite: PRAGMA foreign_keys = ON)
    A-->>CM: Connection
    CM-->>D: ok
    D-->>P: ok
    alt error de conexión
        A--xCM: SQLException
        CM--xP: ConnectionException (mensaje claro + causa)
    end
```

### 5.2 Transacción con callback (COMMIT / ROLLBACK)

```mermaid
sequenceDiagram
    participant App as Aplicación
    participant D as DefaultDBComponent
    participant TM as TransactionManager
    participant QE as QueryExecutor
    participant C as Connection

    App->>D: executeInTransaction(ops -> {...})
    D->>TM: execute(callback, this)
    TM->>C: setAutoCommit(false)
    TM->>App: callback.doInTransaction(ops)
    App->>D: ops.executeUpdate("INSERT ...", p1)
    D->>QE: executeUpdate(...)
    QE->>C: prepareStatement / executeUpdate
    App->>D: ops.executeUpdate("UPDATE ...", p2)
    D->>QE: executeUpdate(...)
    alt todo correcto
        TM->>C: commit()
    else alguna operación lanza excepción
        TM->>C: rollback()
        TM--xApp: relanza la excepción
    end
    TM->>C: setAutoCommit(true)
```

---

## 6. Justificación de interfaces, herencia y polimorfismo

| Mecanismo | Dónde | Por qué es necesario (no decorativo) |
|-----------|-------|--------------------------------------|
| **Interfaz** | `DBComponent` y sus 5 sub-interfaces | La aplicación depende de un contrato, no de una implementación. Se podría sustituir `DefaultDBComponent` sin tocar la GUI. |
| **Herencia de interfaces** | `DBComponent extends ConnectionOperations, QueryOperations, ...` | Cada panel recibe solo la capacidad que necesita (`MetadataPanel` no puede hacer `COMMIT`). |
| **Interfaz (SPI)** | `DatabaseAdapter` | Contrato que debe cumplir cualquier gestor. Es el punto de extensión de RNF-04. |
| **Herencia de clases** | `AbstractDatabaseAdapter` → `PostgreSQLAdapter`, `SQLiteAdapter` | Reutiliza el algoritmo común de apertura de conexión (Template Method); cada subclase solo define lo que la diferencia. |
| **Polimorfismo** | `ConnectionManager` y `MetadataReader` invocan `adapter.openConnection()`, `adapter.getMetadataSchema()`, `adapter.isSystemTable()` | El mismo código del núcleo funciona con cualquier gestor; no hay `switch`/`if` por tipo de gestor fuera de los adaptadores (RNF-02). |
| **Interfaz interna** | `ConnectionProvider` | Los servicios dependen de una abstracción, no de `ConnectionManager` concreto. |
| **Interfaz funcional** | `TransactionCallback<T>` | Permite pasar "un bloque de operaciones" como lambda para ejecutarlo dentro de una transacción. |
| **Herencia de excepciones** | `DBComponentException` y subclases | Captura específica o general (polimórfica) de errores. |
| **Herencia en GUI** | `AbstractDemoPanel`, `ResultTableModel extends AbstractTableModel` | Comportamiento común de los paneles; adaptación de `QueryResult` al `JTable` de Swing. |

Patrones de diseño empleados (todos sencillos y con un propósito concreto):
**Facade** (`DBComponent`), **Template Method** (`AbstractDatabaseAdapter`), **Strategy/Adapter** (adaptadores de gestor), **Registry + Factory** (`AdapterRegistry`, `DBComponentFactory`), **Builder** (`ConnectionConfig`), **DTO inmutable** (`record`s).

---

## 7. Diferencias entre gestores y dónde se resuelven

| Aspecto | PostgreSQL | SQLite | Resuelto en |
|---------|-----------|--------|-------------|
| URL JDBC | `jdbc:postgresql://host:puerto/base` | `jdbc:sqlite:/ruta/archivo.db` | `buildUrl()` de cada adaptador |
| Parámetros obligatorios | host, base, usuario (puerto por defecto 5432, contraseña) | ruta del archivo | `validate()` de cada adaptador |
| Autenticación | usuario / contraseña | no aplica | `buildProperties()` (SQLite la omite) |
| Claves foráneas | siempre activas | **desactivadas por defecto**; requieren `PRAGMA foreign_keys = ON` en cada conexión | `SQLiteAdapter.configureConnection()` |
| Esquema para metadatos | `public` | sin esquemas (`null`) | `getMetadataSchema()` |
| Tablas internas | en otros esquemas (`pg_catalog`), ya excluidas al filtrar por `public` | `sqlite_sequence`, `sqlite_master`… | `SQLiteAdapter.isSystemTable()` |
| Tipos de datos | estrictos | tipado dinámico ("afinidad"); los metadatos devuelven el tipo declarado | Se documenta; afecta a pruebas |
| Error dentro de transacción | la transacción queda **abortada** hasta `ROLLBACK` | se puede continuar | Comportamiento a mostrar en la demo de transacciones |
| Concurrencia | servidor multiusuario | bloqueo del archivo (un escritor) | Una conexión por instancia (A7) |

---

## 8. Formato de los archivos externos

### 8.1 `Queries.json` [C — formato del enunciado]

Objeto JSON plano: clave = nombre de la consulta, valor = SQL con parámetros posicionales `?`.

```json
{
  "listarUsuarios": "SELECT * FROM usuarios",
  "buscarUsuario": "SELECT * FROM usuarios WHERE id = ?"
}
```

Reglas de validación de `NamedQueryLoader` [R]:
- La raíz debe ser un objeto JSON.
- Cada valor debe ser un texto no vacío.
- Los nombres no pueden estar vacíos (los duplicados los detecta el propio parser).

### 8.2 `Model.yml` [R — estructura propuesta e implementada]

La estructura refleja los mismos conceptos que pide RF-07 (tablas, columnas, tipos, PK, FK), para mantener coherencia en todo el componente:

```yaml
name: tienda               # nombre del modelo (obligatorio)
version: "1.0"             # versión del modelo (opcional)
tables:                    # al menos una tabla
  - name: usuarios
    columns:               # al menos una columna
      - name: id
        type: INTEGER
        nullable: false
      - name: nombre
        type: VARCHAR
        length: 100        # opcional
        nullable: false
      - name: email
        type: VARCHAR
        length: 150        # nullable por defecto: true
    primaryKey: [id]       # lista: admite claves compuestas
  - name: pedidos
    columns:
      - { name: id, type: INTEGER, nullable: false }
      - { name: usuario_id, type: INTEGER, nullable: false }
      - { name: total, type: DECIMAL }
    primaryKey: [id]
    foreignKeys:
      - column: usuario_id
        references:
          table: usuarios
          column: id
```

Reglas de validación de `DataModelValidator` [R]:
1. `name` presente y no vacío; existe al menos una tabla.
2. Nombres de tabla únicos; cada tabla tiene al menos una columna.
3. Nombres de columna únicos dentro de su tabla; cada columna tiene `type`.
4. Las columnas de `primaryKey` existen en la tabla.
5. Cada `foreignKey` referencia una columna local existente y una tabla/columna existentes en el modelo.

> El conjunto de tipos (`INTEGER`, `VARCHAR`, …) solo necesitaría restringirse si se elige la opción A2-c (generar DDL). Con A2-a basta con exigir que no esté vacío.

---

## 9. Trazabilidad requisito → diseño

| Requisito | Clases responsables |
|-----------|---------------------|
| RF-01 Conectar | `ConnectionOperations`, `ConnectionConfig`, `ConnectionManager`, `AdapterRegistry`, `*Adapter` |
| RF-02 Desconectar | `ConnectionManager.disconnect()` (rollback si procede + `close()`) |
| RF-03 Query privado | `QueryExecutor.run()` (privado), `ResultSetMapper`, `QueryResult` |
| RF-04 Named Query | `NamedQueryLoader`, `NamedQueryRegistry`, `QueryOperations.executeNamed*()` |
| RF-05 Transacciones | `TransactionOperations`, `TransactionManager`, `TransactionCallback` |
| RF-06 Modelo YAML | `DataModelOperations`, `DataModelLoader`, `DataModelValidator`, `DataModel` y DTOs |
| RF-07 Metadatos | `MetadataOperations`, `MetadataReader`, `DatabaseInfo`, `TableMetadata`, … |
| RNF-04 Extensibilidad | `DatabaseAdapter`, `AbstractDatabaseAdapter`, `AdapterRegistry.register()` |
| RNF-05 Excepciones | Jerarquía `DBComponentException` |
| RNF-06 Recursos | `try-with-resources` en `QueryExecutor.run()` y `MetadataReader`; `DBComponent extends AutoCloseable` |
| RG-01…06 | Un panel por sección, cada uno con su interfaz |
| RG-07 | Paneles dependen solo de `com.dbcomponent.api.*` (verificado por prueba en A12-a) |

---

## 10. Estrategia de pruebas (anticipo)

| Prueba (apartado 10 del enunciado) | SQLite | PostgreSQL |
|-----------------------------------|--------|------------|
| Conexión / desconexión | archivo temporal | servidor por variables de entorno (A11) |
| Conexión fallida (gestor desconocido, datos faltantes, credenciales, archivo inválido) | ✔ | ✔ |
| Ejecución de consultas parametrizadas | ✔ | ✔ |
| Carga y ejecución de `Queries.json` (incluye nombre inexistente y JSON mal formado) | ✔ | ✔ |
| Transacción con `COMMIT` | ✔ | ✔ |
| Transacción con `ROLLBACK` (explícito y por excepción en callback) | ✔ | ✔ |
| Carga e interpretación de `Model.yml` (válido e inválido) | independiente de la BD | — |
| Metadatos (info del gestor, tablas, columnas, PK, FK) | ✔ | ✔ |

Herramientas [R]: JUnit 5. Las pruebas de ambos gestores comparten una **clase base abstracta** con los casos comunes y dos subclases que solo aportan la configuración de conexión (otra aplicación de herencia).

---

## 11. Etapas siguientes

Todas las etapas (4 a 14) están completadas. Su desarrollo, decisiones y verificación se explican
en [02-implementacion.md](02-implementacion.md) y
[03-verificacion-requisitos.md](03-verificacion-requisitos.md).
