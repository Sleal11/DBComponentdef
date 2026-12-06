# DBComponent — Implementación (etapas 4 a 14)

Este documento explica **qué se hizo en cada etapa, por qué y cómo se verificó**, siguiendo el
orden de la metodología del enunciado. El diseño previo está en
[01-analisis-y-diseno.md](01-analisis-y-diseno.md) y la verificación requisito por requisito en
[03-verificacion-requisitos.md](03-verificacion-requisitos.md).

Cada etapa corresponde a un commit del repositorio (`git log --oneline`).

---

## Decisiones de diseño adoptadas

Ante las ambigüedades señaladas en la etapa 1 se adoptó, en cada caso, la opción que **se ciñe al
enunciado sin añadir funcionalidades no pedidas**:

| # | Ambigüedad | Decisión |
|---|------------|----------|
| A1 | "Query (Private)" frente a "Consultas" en la GUI | Ejecutor interno con un único método `private run(...)`; métodos públicos de alto nivel que delegan en él. |
| A2 | Qué hacer con `Model.yml` | **Cargar, validar e interpretar** (y mostrar en la GUI). No se crean tablas ni se compara con la BD: no fue solicitado. |
| A3 | Swing o JavaFX | **Swing** (incluido en el JDK). |
| A4 | Bibliotecas JSON/YAML | **Jackson** (`jackson-databind` + `jackson-dataformat-yaml`). |
| A5 | Versión de Java | **Java 17** (LTS); compila y se probó también con JDK 21. |
| A6 | Tipo de excepciones | Jerarquía propia **no comprobada** con la `SQLException` original como causa. |
| A7 | Modelo de conexión | **Una conexión activa por instancia** del componente. |
| A8 | Desconectar con transacción abierta | **ROLLBACK automático** antes de cerrar. |
| A9 | Formato de `Queries.json` | El del enunciado: objeto plano `"nombre": "SQL"` con parámetros `?`. |
| A10 | SQL distinto por gestor | El componente carga el archivo que se le indique; el ejemplo usa SQL portable. |
| A11 | Pruebas con PostgreSQL | Variables de entorno; si no están, las pruebas se omiten. |
| A12 | Garantía de desacoplamiento | **Maven multimódulo** + pruebas automáticas de arquitectura. |

---

## Etapa 4 — Definición de interfaces y clases públicas

**Propósito:** fijar el contrato que verá cualquier aplicación antes de implementar nada.

**Qué se hizo** (paquete `com.dbcomponent.api` y subpaquetes):

- Cinco interfaces, una por responsabilidad: `ConnectionOperations`, `QueryOperations`,
  `TransactionOperations`, `MetadataOperations`, `DataModelOperations`.
- `DBComponent` las **hereda todas** (herencia múltiple de interfaces) y además `AutoCloseable`.
- `TransactionCallback<T>`: interfaz funcional para pasar un bloque de operaciones como lambda.
- Objetos de datos inmutables (`record`): `QueryResult`, `DatabaseDescriptor`, metadatos
  (`DatabaseInfo`, `TableMetadata`, `ColumnMetadata`, `ForeignKeyMetadata`) y modelo
  (`DataModel`, `TableDefinition`, `ColumnDefinition`, `ForeignKeyDefinition`).
- `ConnectionConfig` con patrón *Builder* (cada gestor usa un subconjunto distinto de parámetros).
- Excepciones: `DBComponentException` y seis subclases.

**Regla clave:** ningún tipo público expone `Connection`, `ResultSet` ni `SQLException`.
Lo verifica `CoreArchitectureTest.publicApiDependsOnlyOnItself`.

## Etapa 5 — Proyecto Maven y dependencias

**Propósito:** separar físicamente el componente de la aplicación.

```
pom.xml                 padre (Java 17, versiones centralizadas)
dbcomponent-core/       EL COMPONENTE → dbcomponent-core-1.0.0.jar
dbcomponent-gui/        APLICACIÓN SWING → dbcomponent-demo.jar (ejecutable)
```

| Dependencia | Versión | Alcance en el núcleo | Motivo |
|-------------|---------|----------------------|--------|
| `org.postgresql:postgresql` | 42.7.15 | `runtime` | Driver JDBC. El código no importa ninguna clase suya. |
| `org.xerial:sqlite-jdbc` | 3.54.1.0 | `runtime` | Driver JDBC. Ídem. |
| `jackson-databind` | 2.23.0 | `compile` | Lectura de `Queries.json`. |
| `jackson-dataformat-yaml` | 2.23.0 | `compile` | Lectura de `Model.yml`. |
| `junit-jupiter` | 5.14.5 | `test` | Pruebas. |

Que los drivers sean `runtime` demuestra que el núcleo depende solo de la API estándar `java.sql`.

## Etapa 6 — Conexiones JDBC

**Propósito:** abrir y cerrar conexiones sin que el núcleo sepa con qué gestor trabaja.

| Clase | Papel | Principio |
|-------|-------|-----------|
| `DatabaseAdapter` | Contrato de cada gestor | Interfaz |
| `AbstractDatabaseAdapter` | `openConnection` **final**: `validate → driver disponible → buildUrl → buildProperties → DriverManager → configureConnection` | Herencia + *Template Method* |
| `PostgreSQLAdapter` | host/puerto/base/usuario, esquema `public`, `stringtype=unspecified` | Redefinición |
| `SQLiteAdapter` | ruta de archivo, sin credenciales, `PRAGMA foreign_keys = ON`, tablas `sqlite_*` | Redefinición |
| `AdapterRegistry` | Identificador → adaptador; `register()` añade gestores | Extensibilidad |
| `ConnectionManager` | Única conexión activa; cierre con rollback | Polimorfismo (solo conoce la interfaz) |
| `ConnectionProvider` | Lo que los demás servicios necesitan de la conexión | Inversión de dependencias |
| `DBComponentFactory` / `DefaultDBComponent` | Creación y fachada | *Factory* + *Facade* |

**Manejo de errores:** gestor no soportado (lista los disponibles), parámetros faltantes (mensaje
por campo), driver ausente del classpath, servidor inaccesible, credenciales incorrectas, carpeta
de SQLite inexistente, doble conexión. Todos como `ConnectionException` con la causa JDBC.

**Verificación:** `AdapterTest` (sin BD, incluye registrar un gestor nuevo sin tocar el núcleo) y
las pruebas de conexión de `AbstractDBComponentTest` ejecutadas en ambos gestores.

## Etapa 7 — Consultas y Named Queries

**Propósito:** ejecutar SQL de forma segura sin exponer JDBC.

- `QueryExecutor`: `executeQuery`, `executeUpdate` y `execute` (genérico) convergen en el método
  **privado** `run(sql, params, action)`, único lugar donde se crea un `PreparedStatement`. Ahí:
  1. comprueba que el número de parámetros coincide con los `?` (`ParameterMetaData`), con un
     mensaje claro e idéntico en ambos gestores;
  2. enlaza los valores con `setObject` (nunca concatenación → sin inyección SQL);
  3. cierra todo con `try-with-resources`;
  4. traduce `SQLException` a `QueryExecutionException` (que conserva el SQL).
- `ResultSetMapper` copia las filas a `QueryResult` y convierte los tipos propios del driver a
  texto, para que ninguna clase de PostgreSQL/SQLite llegue a la aplicación.
- Named Queries, separadas en tres responsabilidades:
  - `NamedQueryLoader`: lee y valida el JSON (raíz objeto, valores texto no vacíos, sin nombres
    duplicados). No sabe nada de bases de datos.
  - `NamedQueryRegistry`: guarda y busca por nombre. No sabe nada de JSON.
  - `QueryExecutor`: ejecuta. No sabe nada de nombres.

**Verificación:** prueba de inyección SQL (`' OR '1'='1` y `DROP TABLE` como dato), recuento de
parámetros, SQL inválido, restricciones PK/FK/NOT NULL, `Queries.json` válido e inválido.

## Etapa 8 — Transacciones

**Propósito:** agrupar operaciones con COMMIT/ROLLBACK y estados siempre coherentes.

- El estado **no se guarda en una variable**: se consulta `connection.getAutoCommit()`. No puede
  desincronizarse de la conexión real.
- Modo explícito: `beginTransaction()`, `commit()`, `rollback()`, `isTransactionActive()`.
- Modo callback: `executeInTransaction(ops -> ...)` hace COMMIT si el bloque termina y ROLLBACK si
  lanza **cualquier** excepción (de la BD o de la aplicación), y la relanza.
- Si el COMMIT falla, se revierte. Siempre se restaura el auto-commit.
- El bloque recibe `QueryOperationsView`, que **solo** implementa `QueryOperations`: no puede
  desconectar ni confirmar a mitad, ni siquiera con un *cast*.
- `disconnect()` con transacción abierta hace ROLLBACK (nunca se confirma nada implícitamente).

**Verificación:** 10 pruebas por gestor (commit persistente tras reconectar, rollback explícito,
rollback por error de BD y por excepción de la aplicación, estados inválidos, desconexión).

## Etapa 9 — Modelo de datos YAML

**Propósito:** leer e interpretar `Model.yml` (decisión A2: sin modificar la base de datos).

Tres pasos separados, como recomienda el enunciado:

1. **Lectura** — `ModelDocument` refleja literalmente el archivo; Jackson lo rellena y rechaza
   propiedades desconocidas (detecta erratas como `nulable`).
2. **Interpretación** — `DataModelLoader` lo convierte en los `record` públicos, aplicando valores
   por defecto (`nullable: true`) y aceptando `primaryKey: id` como lista de un elemento.
3. **Validación** — `DataModelValidator` comprueba la coherencia y **acumula todos los errores**.

### Formato de `Model.yml` (definitivo)

```yaml
name: tienda                 # obligatorio
version: "1.0"               # opcional
tables:                      # obligatorio, al menos una tabla
  - name: usuarios           # obligatorio, único
    columns:                 # obligatorio, al menos una
      - name: id             # obligatorio, único en la tabla
        type: INTEGER        # obligatorio (texto libre)
        nullable: false      # opcional, por defecto true
      - name: nombre
        type: VARCHAR
        length: 100          # opcional, entero positivo
    primaryKey: [id]         # opcional; lista (clave compuesta) o valor único
    foreignKeys:             # opcional
      - column: usuario_id   # columna de esta tabla
        references:
          table: usuarios    # tabla del modelo
          column: id         # columna de esa tabla
```

Reglas de validación:

| # | Regla | Ejemplo de mensaje |
|---|-------|--------------------|
| 1 | El modelo tiene `name` y al menos una tabla | `falta el nombre del modelo ('name')` |
| 2 | Tablas con nombre único (sin distinguir mayúsculas) y al menos una columna | `tabla 'A': el nombre está repetido` |
| 3 | Columnas con nombre único y `type`; `length` positiva | `tabla 'a', columna 'x': falta el tipo ('type')` |
| 4 | La clave primaria usa columnas existentes, sin repetir | `la clave primaria usa la columna inexistente 'nada'` |
| 5 | Cada FK usa una columna local existente y referencia tabla y columna existentes | `referencia la columna inexistente 'a.zz'` |
| — | Propiedades desconocidas / tipos incorrectos / YAML mal formado / vacío | `propiedad desconocida 'nulable' en 'tables[0].columns[0]' (línea 5)` |

**Verificación:** `DataModelLoaderTest` (8 pruebas: modelo válido, 11 errores a la vez, erratas,
tipos incorrectos, sintaxis, vacío, inexistente, carga sin conexión).

## Etapa 10 — Metadatos

**Propósito:** consultar la estructura de la BD con `DatabaseMetaData`.

`MetadataReader` usa `getDatabaseProductName/Version`, `getDriverName/Version`, `getTables`,
`getColumns`, `getPrimaryKeys` y `getImportedKeys`. **No contiene ningún `if` por gestor**: el
esquema (`public` / ninguno) y el filtro de tablas internas los aporta el adaptador activo.

Detalles resueltos:
- `_` y `%` son comodines en los patrones de `DatabaseMetaData`: se escapan y se filtra por
  nombre exacto (prueba `underscoreInNameIsNotAWildcard`).
- PostgreSQL guarda los nombres en minúsculas: se acepta `USUARIOS` si hay una única coincidencia.
- Columnas en orden de definición (`ORDINAL_POSITION`) y PK compuestas en orden (`KEY_SEQ`).

### Diferencias observadas entre gestores (datos reales del driver)

| Dato | PostgreSQL 16 | SQLite 3.54 |
|------|---------------|-------------|
| Tipo de `INTEGER` | `int4` | `INTEGER` |
| Tipo de `DECIMAL(10,2)` | `numeric` | `DECIMAL` |
| Tamaño informado de `INTEGER` | 10 | 2000000000 (valor por defecto del driver) |
| `id INTEGER PRIMARY KEY` admite NULL | No | **Sí** (SQLite lo trata como alias de `rowid`) |
| Nombre de la FK | `pedidos_usuario_id_fkey` | vacío (SQLite no la nombra si no se declara) |
| Tras un error dentro de una transacción | solo admite ROLLBACK | permite continuar |

El componente **muestra lo que informa cada gestor** sin maquillarlo; estas diferencias son
propias de los gestores, no errores del componente.

## Etapa 11 — Interfaz gráfica (Swing)

**Propósito:** demostrar todas las funcionalidades a través de la API pública.

| Pestaña | Clase | Interfaz que recibe |
|---------|-------|---------------------|
| 1. Conexión | `ConnectionPanel` | `ConnectionOperations` |
| 2. Consultas SQL | `SqlQueryPanel` | `QueryOperations` |
| 3. Named Queries | `NamedQueryPanel` | `QueryOperations` |
| 4. Transacciones | `TransactionPanel` | `TransactionOperations` + `QueryOperations` |
| 5. Modelo de datos | `DataModelPanel` | `DataModelOperations` |
| 6. Metadatos | `MetadataPanel` | `MetadataOperations` |

- `DemoApplication.main` es la **raíz de composición**: único punto que usa `DBComponentFactory`.
- `AbstractDemoPanel` (herencia): ejecución en segundo plano en un único hilo (`BackgroundTasks`;
  una conexión JDBC no admite operaciones simultáneas), errores uniformes y los ganchos
  `onConnectionChanged` / `onShown` que cada panel redefine (polimorfismo).
- El combo de gestores se llena con `getSupportedDatabases()`; los campos se habilitan según
  `fileBased`. Un gestor nuevo aparecería sin modificar la GUI.
- Utilidades: `ResultTableModel` (adapta `QueryResult` a `JTable`, muestra `NULL`),
  `ParameterParser` (texto → valores: `1, 'Ana', null, 25.5`) y `SqlScriptSplitter` (guiones
  con `;` respetando comillas y comentarios).

Capturas reales (SQLite y PostgreSQL) en [capturas/](capturas/).

## Etapas 12 y 13 — Integración, pruebas y corrección de errores

Se ejecutó la aplicación real en un servidor gráfico virtual y se recorrieron las seis pestañas con
ambos gestores. Errores encontrados y corregidos:

| Problema | Corrección |
|----------|-----------|
| Archivo YAML vacío se informaba como "formato incorrecto" | Se detecta antes de interpretar: "el archivo está vacío". |
| Un error de sintaxis YAML llegaba envuelto y no se reconocía | Se busca el `JsonParseException` en la cadena de causas. |
| La pestaña Metadatos no mostraba tablas creadas después de conectar | Gancho `onShown()`: se recarga al abrir la pestaña. |
| `connect()` mantenía el bloqueo durante la conexión de red (podía congelar la GUI) | La conexión se abre fuera del bloqueo y se revalida al guardarla. |
| Si el rollback de `executeInTransaction` fallaba, se perdía el error original | Se conserva como excepción suprimida. |
| Doble clic en "Conectar" mostraba un error confuso | El botón se desactiva mientras se conecta. |
| Avisos del compilador (API obsoleta de Jackson, `this-escape`) | Eliminados: compilación sin avisos. |

Además se añadieron **pruebas de arquitectura** que fallan si alguien rompe el diseño:

- `CoreArchitectureTest`: el núcleo no usa Swing/AWT/JavaFX ni clases de drivers; `api` no depende
  de nada interno ni de JDBC; la lectura de JSON/YAML no usa JDBC; solo `adapter` conoce gestores.
- `ArchitectureTest` (GUI): la GUI solo importa `com.dbcomponent.api.*`, nunca `java.sql`, y
  `DBComponentFactory` solo desde `DemoApplication`.

Resultado final: **112 pruebas, 0 fallos** (36 de ellas se ejecutan en PostgreSQL y otras 36 en SQLite).

## Etapa 14 — Documentación

- Javadoc en español en todas las clases, interfaces y métodos públicos
  (`mvn javadoc:javadoc`, sin avisos).
- [README.md](../README.md): compilación, ejecución, pruebas, uso desde otra aplicación y cómo
  añadir un gestor.
- Este documento, el de diseño y el de verificación.

---

## Cómo añadir un gestor nuevo (ejemplo: MySQL)

1. Añadir el driver al `pom.xml` (`com.mysql:mysql-connector-j`, alcance `runtime`).
2. Crear la clase (en el componente o **en la propia aplicación**):

```java
public class MySQLAdapter extends AbstractDatabaseAdapter {
    private static final DatabaseDescriptor DESCRIPTOR = new DatabaseDescriptor("mysql", "MySQL", false, 3306);

    @Override public DatabaseDescriptor getDescriptor() { return DESCRIPTOR; }
    @Override protected String getDriverClassName() { return "com.mysql.cj.jdbc.Driver"; }

    @Override protected void validate(ConnectionConfig c) {
        require(!isBlank(c.getHost()), "debe indicar el servidor (host).");
        require(!isBlank(c.getDatabase()), "debe indicar el nombre de la base de datos.");
    }

    @Override protected String buildUrl(ConnectionConfig c) {
        int port = c.getPort() != null ? c.getPort() : 3306;
        return "jdbc:mysql://" + c.getHost() + ":" + port + "/" + c.getDatabase();
    }
}
```

3. Registrarlo: `AdapterRegistry r = AdapterRegistry.withDefaults(); r.register(new MySQLAdapter());`
   y `DBComponentFactory.create(r)`.

No se modifica ninguna clase existente: ni `ConnectionManager`, ni `QueryExecutor`, ni
`MetadataReader`, ni la GUI (el combo lo muestra automáticamente). La prueba
`AdapterTest.newDatabaseCanBeRegisteredWithoutChangingCore` demuestra este mecanismo.

---

## Elementos añadidos que el enunciado no menciona explícitamente

Para cumplir el principio "no inventar requisitos", se listan aquí los elementos añadidos y su
justificación. Todos son **apoyos** a requisitos existentes, no funcionalidades nuevas:

| Elemento | Requisito al que sirve |
|----------|-----------------------|
| `execute()` / `executeNamed()` genéricos (filas o recuento) | GUI "Consultas" y "Named Queries": la aplicación no necesita saber si el SQL es SELECT. |
| `getNamedQueryParameterCount(name)` | Ejecutar Named Queries "con los parámetros correspondientes" sin que la aplicación vea el SQL. |
| Comprobación del número de parámetros | Manejo de errores homogéneo en ambos gestores. |
| `stringtype=unspecified` en PostgreSQL | Permite que valores escritos como texto en la GUI se conviertan al tipo de la columna. |
| `getSupportedDatabases()` / `DatabaseDescriptor` | GUI "seleccionar el gestor" sin escribir la lista en la GUI (genericidad). |
| Historial en la pestaña Transacciones | Demostrar COMMIT y ROLLBACK de forma visible. |
| Pruebas de arquitectura | Verificar que el desacoplamiento se cumple de verdad, no solo en la documentación. |
