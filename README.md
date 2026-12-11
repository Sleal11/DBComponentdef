# DBComponent

Componente Java de acceso a bases de datos relacionales, **genérico, desacoplado y reutilizable**,
compatible con **PostgreSQL** y **SQLite** mediante JDBC, acompañado de una aplicación Swing que
demuestra todas sus funcionalidades.

Proyecto universitario — Programación Visual.

![Aplicación de demostración: Named Queries](docs/capturas/3-named-queries.png)

## Funcionalidades

| Funcionalidad | API (`com.dbcomponent.api`) |
|---------------|-----------------------------|
| Conectar / desconectar | `connect(ConnectionConfig)`, `disconnect()`, `isConnected()` |
| Consultas parametrizadas (mecanismo privado con `PreparedStatement`) | `executeQuery`, `executeUpdate`, `execute` |
| Named Queries desde `Queries.json` | `loadNamedQueries`, `executeNamedQuery`, `executeNamedUpdate`, `executeNamed` |
| Transacciones (COMMIT / ROLLBACK) | `beginTransaction`, `commit`, `rollback`, `executeInTransaction` |
| Modelo de datos desde `Model.yml` | `loadDataModel` |
| Metadatos (`DatabaseMetaData`) | `getDatabaseInfo`, `listTables`, `describeTable` |

## Estructura

```
DBComponentdef/
├── pom.xml                  proyecto padre (Maven multimódulo, Java 17)
├── dbcomponent-core/        EL COMPONENTE (jar reutilizable, sin dependencias de GUI)
│   └── src/main/java/com/dbcomponent/
│       ├── api/             contrato público: interfaces, DTOs, excepciones
│       ├── core/            fachada (DefaultDBComponent) y fábrica (DBComponentFactory)
│       ├── connection/      conexión activa (ConnectionManager)
│       ├── adapter/         PostgreSQLAdapter, SQLiteAdapter, AdapterRegistry
│       ├── query/           ejecutor privado y Named Queries
│       ├── transaction/     TransactionManager
│       ├── metadata/        MetadataReader
│       └── datamodel/       carga y validación de Model.yml
├── dbcomponent-gui/         APLICACIÓN DE DEMOSTRACIÓN (Swing)
│   └── src/main/resources/  Queries.json y Model.yml de ejemplo
├── servidor-subastas/       PLATAFORMA DE SUBASTAS EN TIEMPO REAL (pone a prueba el componente)
│   ├── config/              script SQL del modelo, datos iniciales y consultas con nombre
│   └── src/main/java/subastas/{contrato, servidor, cliente}
└── docs/                    diseño, implementación, verificación, UML y capturas
```

## Plataforma de subastas en tiempo real (puesta a prueba del componente)

Subastas al estilo eBay, **cliente-servidor por sockets TCP**, con PostgreSQL y el modelo de
`servidor-subastas/config/subastas_tiempo_real.sql`. El servidor usa DBComponent para todo:
crear la base, ejecutar el script, las consultas con nombre y las transacciones. El cliente es
JavaFX. La explicación de cada archivo y la guía para defenderlo están en
[docs/subastas/GUIA-DEFENSA.md](docs/subastas/GUIA-DEFENSA.md).

```bash
./mvnw -DskipTests install
cd servidor-subastas
java -jar target/subastas-servidor.jar      # servidor (crea la base si no existe)
java -jar target/subastas-cliente.jar       # cada cliente
```

![Cliente JavaFX de subastas](docs/subastas/cliente-javafx.png)

## Requisitos

- **JDK 17 o superior** (por ejemplo [Eclipse Temurin](https://adoptium.net/)). Compruébelo con
  `java -version`; la variable `JAVA_HOME` debe apuntar a ese JDK.
- **No hace falta instalar Maven**: el proyecto incluye el *Maven Wrapper* (`mvnw` / `mvnw.cmd`),
  que descarga la versión correcta de Maven la primera vez.
- (Opcional) Un servidor PostgreSQL para usar ese gestor y ejecutar sus pruebas.

## Compilar

En **Windows** (PowerShell o CMD), desde la carpeta del proyecto:

```powershell
.\mvnw.cmd clean install
```

En **Linux / macOS**:

```bash
./mvnw clean install
```

(Si ya tiene Maven instalado, `mvn clean install` es equivalente.)

Genera `dbcomponent-core/target/dbcomponent-core-1.0.0.jar` (el componente) y
`dbcomponent-gui/target/dbcomponent-demo.jar` (la aplicación ejecutable, con todas las dependencias).

## Ejecutar la aplicación

```bash
java -jar dbcomponent-gui/target/dbcomponent-demo.jar
```

O con el wrapper (tras compilar):

```powershell
.\mvnw.cmd -pl dbcomponent-gui exec:java
```

Recorrido sugerido:

1. **Conexión**: elija SQLite (basta con la ruta del archivo; se crea si no existe) y pulse *Conectar*.
2. **Named Queries**: *Cargar Queries.json de ejemplo*, ejecute `crearTablaUsuarios`,
   `crearTablaPedidos` e `insertarUsuario` con valores como `1, 'Ana', 'ana@correo.com'`.
3. **Consultas SQL**: escriba cualquier sentencia con parámetros `?`.
4. **Transacciones**: pruebe BEGIN → sentencia → ROLLBACK, y el guion automático dos veces
   (la segunda falla y se revierte entero).
5. **Modelo de datos**: *Cargar Model.yml de ejemplo*.
6. **Metadatos**: tablas, columnas, tipos, clave primaria y claves foráneas.

## Pruebas

```powershell
.\mvnw.cmd test
```

Las pruebas de SQLite se ejecutan siempre. Las de PostgreSQL se **omiten** salvo que se indique
un servidor mediante variables de entorno:

```bash
DBCOMP_PG_HOST=localhost DBCOMP_PG_PORT=5432 DBCOMP_PG_DB=dbcomponent_test DBCOMP_PG_USER=dbcomp DBCOMP_PG_PASSWORD=dbcomp ./mvnw test
```

En Windows PowerShell:

```powershell
$env:DBCOMP_PG_HOST="localhost"; $env:DBCOMP_PG_DB="dbcomponent_test"; $env:DBCOMP_PG_USER="dbcomp"; $env:DBCOMP_PG_PASSWORD="dbcomp"; .\mvnw.cmd test
```

Para crear esa base de datos de pruebas en un PostgreSQL local (en Linux; en Windows ejecute las
dos sentencias SQL desde `psql` o pgAdmin):

```bash
sudo -u postgres psql -c "CREATE USER dbcomp WITH PASSWORD 'dbcomp';" -c "CREATE DATABASE dbcomponent_test OWNER dbcomp;"
```

Resultado con ambos gestores: 112 pruebas, 0 fallos. Incluye pruebas de arquitectura que
fallan si el núcleo llega a depender de la GUI o de un driver concreto, o si la GUI usa algo
distinto de la API pública.

## Documentación del código (Javadoc)

```powershell
.\mvnw.cmd javadoc:javadoc
```

Resultado en `dbcomponent-core/target/reports/apidocs/index.html`.

## Usar el componente desde otra aplicación

Añada la dependencia `com.dbcomponent:dbcomponent-core:1.0.0` y use solo la API pública:

```java
try (DBComponent db = DBComponentFactory.create()) {
    db.connect(ConnectionConfig.builder("sqlite").database("tienda.db").build());
    // o: ConnectionConfig.builder("postgresql").host("localhost").database("tienda")
    //            .username("usuario").password("clave").build()

    db.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 1, "Ana");
    QueryResult r = db.executeQuery("SELECT * FROM usuarios WHERE id = ?", 1);
    System.out.println(r.getValue(0, "nombre"));

    db.loadNamedQueries(Path.of("Queries.json"));
    QueryResult usuarios = db.executeNamedQuery("listarUsuarios");

    db.executeInTransaction(ops -> {          // COMMIT si todo va bien, ROLLBACK si algo falla
        ops.executeUpdate("INSERT INTO pedidos (id, usuario_id) VALUES (?, ?)", 10, 1);
        ops.executeUpdate("UPDATE usuarios SET email = ? WHERE id = ?", "ana@correo.com", 1);
        return null;
    });

    DataModel model = db.loadDataModel(Path.of("Model.yml"));
    TableMetadata pedidos = db.describeTable("pedidos");
} catch (DBComponentException e) {
    System.err.println(e.getMessage());
}
```

Para añadir otro gestor (por ejemplo MySQL) basta con una subclase de `AbstractDatabaseAdapter`
registrada en un `AdapterRegistry`, sin modificar el componente. Ver
[docs/02-implementacion.md](docs/02-implementacion.md#cómo-añadir-un-gestor-nuevo-ejemplo-mysql).

## Documentación

| Documento | Contenido |
|-----------|-----------|
| [01 — Análisis y diseño](docs/01-analisis-y-diseno.md) | Requisitos, ambigüedades y alternativas, arquitectura, diagramas UML |
| [02 — Implementación](docs/02-implementacion.md) | Cada etapa: propósito, decisiones, clases, verificación; formatos JSON/YAML |
| [03 — Verificación de requisitos](docs/03-verificacion-requisitos.md) | Cada punto del enunciado frente al código y las pruebas |
| [docs/uml/](docs/uml/) | Diagramas UML en SVG |
| [docs/capturas/](docs/capturas/) | Capturas de la aplicación con SQLite y PostgreSQL |
| [Guía de la plataforma de subastas](docs/subastas/GUIA-DEFENSA.md) | Explicación de cada archivo de las subastas y cómo defender el proyecto |
