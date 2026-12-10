# Simulacro de subastas — bitácora del proyecto

Proyecto complementario de **DBComponent**: un sistema de subastas en línea (solo la parte de
subastas, al estilo de eBay) con arquitectura **cliente-servidor mediante sockets**, cuyo servidor
guarda todo usando DBComponent. Sirve para **poner a prueba el componente** en una aplicación real.

Este documento registra **todo el proceso**, en orden: de dónde salieron los requisitos, qué se
decidió y por qué, cómo se construyó cada etapa y cómo se verificó.

| Rama | Uso |
|------|-----|
| `pruebas` | desarrollo y experimentos (aquí se construye todo) |
| `correcciones` | arreglos de errores |
| `producto-final` | solo versiones verificadas |

---

## Etapa 0 — Origen de los requisitos: los audios

Los requisitos llegaron en dos notas de voz de WhatsApp (39 s y 1 min 41 s). Se transcribieron
con un reconocedor de voz local (Whisper *small*, ejecutado sin conexión con `sherpa-onnx`).

### Transcripción automática (literal)

> **Audio 1 (0:39):** «Ajá, vos tenéis que hacer un socket, una verguita cliente servidora. Ya el
> protocolo que vas a usar ya depende del proyecto tuyo. El mío fue de HSP. Este, no, y eso tenéis
> que, o sea, el cliente tiene que, por medio de los contratos, pedirle al servidor tal cosa como
> "édame". El monto más alto de la apuesta, el ganador de la apuesta, cuando cierran el margen de
> las apuestas para... Porque nada, de que hacer rollo ya no se puede hacer. Esos elementos
> deberías hacerlo.»

> **Audio 2 (1:41):** «Claro, el trabajo de programas invisible es bastante extenso, porque primero
> es establecer la conexión cliente-servidor mediante socket. Eso es lo que hace un socket. El
> socket lo que hace es, desde mi terminal, yo poderme conectar hasta... Tu vas a hacer datos y
> pedirle los datos para dar la redundancia. Pero saben, muchos tipos de eso, o sea muchos
> protocolos que pueden ser utilizados para el intercambio de información, por eso que quiero que
> hables de eso con Cloud. Y ahí le pregunté a Mestre a ver si tenemos información del proyecto. Y
> bueno también lo que me da mala atención y quiero ver, me preocupa, es la parte del interfaz, o
> sea, supongo que el interfaz que hay que hacer, como yo lo entiendo ahorita, es la interfaz de la
> conexión que se establece mediante el cliente del servidor por el SOKE. A eso hay que hacer una
> interfaz. Creo, yo creo. Porque cuando yo estaba en la electiva todo era mediante terminal. Tu
> base a el programa probaba en la terminal. la conexión, pero supongo que de eso le puedes hacer
> una parte visual. Cualquier véraga, yo le voy a preguntar, también le puedo preguntar al
> profesor, yo tengo su número y le puedo escribir a ver qué me dice. Entonces...»

### Interpretación (lo que se entiende que piden)

Correcciones evidentes del reconocedor: «programas invisible» = *Programación Visual*;
«Cloud» = *Claude*; «SOKE» = *socket*; «verguita» = expresión coloquial para «cosa».

| # | Lo que dice el audio | Requisito que se deriva | Confianza |
|---|----------------------|-------------------------|-----------|
| A1 | «tenéis que hacer un socket, una cosa cliente-servidor» | Arquitectura **cliente-servidor con sockets** | Alta |
| A2 | «el protocolo depende del proyecto tuyo; el mío fue HSP» | El **protocolo de intercambio** se elige y se justifica («HSP» probablemente es *HTTP*) | Media |
| A3 | «el cliente, por medio de los contratos, le pide al servidor…» | El cliente usa **interfaces (contratos)** para pedir datos al servidor | Alta |
| A4 | «…el monto más alto de la apuesta» | Consultar la **puja más alta** de una subasta | Alta |
| A5 | «…el ganador de la apuesta» | Consultar el **ganador** de una subasta | Alta |
| A6 | «…cuando cierran el margen de las apuestas» | Consultar **cuándo cierra** la subasta | Alta |
| A7 | «…porque [después] ya no se puede [pujar]» | Tras el cierre **no se aceptan pujas** | Media (frase entrecortada) |
| A8 | «muchos protocolos… quiero que hables de eso con Claude» | Analizar y **justificar el protocolo** | Alta |
| A9 | «hay que hacer una interfaz… de la conexión cliente-servidor» | **Interfaz gráfica** para la conexión y la operación (en la electiva era por terminal) | Media («creo, yo creo») |
| A10 | (mensaje del usuario) «el complemento de DBComponent es ponerlo a prueba» | El servidor **persiste con DBComponent** y usa sus funciones | Alta |
| A11 | (mensaje del usuario) «simulacro de subastas como eBay, solo subastas» | Dominio: **subastas** (no carrito, pagos ni envíos) | Alta |

---

## Etapa 1 — Análisis y diseño

### 1.1 Requisitos confirmados

- **RF1** Conexión cliente-servidor por **sockets TCP**; varios clientes a la vez.
- **RF2** Identificarse con un nombre de usuario.
- **RF3** Publicar una subasta: título, descripción, precio inicial, incremento mínimo y duración.
- **RF4** Ver la lista de subastas y el detalle de una (con el historial de pujas).
- **RF5** Pujar por una subasta abierta.
- **RF6** Consultar la **puja más alta** (monto y postor). *(A4)*
- **RF7** Consultar el **ganador** de una subasta. *(A5)*
- **RF8** Consultar **cuándo cierra** una subasta (fecha y tiempo restante). *(A6)*
- **RF9** Al llegar la hora de cierre, la subasta **se cierra sola**, se fija el ganador y **ya no se
  aceptan pujas**. *(A7)*
- **RF10** El cliente pide todo **a través de un contrato** (interfaz Java). *(A3)*
- **RF11** **Interfaz gráfica** para el cliente y para el servidor (incluida la vista de la conexión). *(A9)*
- **RF12** El servidor guarda todo **con DBComponent**, en PostgreSQL o SQLite. *(A10)*

### 1.2 Ambigüedades y decisiones

| # | Ambigüedad | Decisión | Motivo |
|---|-----------|----------|--------|
| D1 | ¿Qué protocolo? (A2, A8) | **Protocolo propio sobre TCP**: un mensaje **JSON por línea** (UTF-8). Ver 1.5 | El requisito es «hacer un socket»: con HTTP la librería ocultaría el socket. Un protocolo propio muestra el diseño del contrato, es fácil de leer y de depurar, y JSON ya lo usa DBComponent (Jackson) |
| D2 | ¿«Interfaz» = GUI o contrato? (A9) | **Las dos cosas**: contrato Java (`ServicioSubastas`) y GUI Swing en cliente y servidor. El servidor muestra los clientes conectados y el tráfico; el cliente tiene una pestaña con los mensajes del socket | Cubre las dos lecturas del audio |
| D3 | ¿Pujar después del cierre? (A7) | Rechazado con error `SUBASTA_CERRADA` | Regla de eBay y lo que se entiende del audio |
| D4 | Usuarios y contraseñas | Solo **nombre de usuario** (se crea al entrar por primera vez) | Es un simulacro; la seguridad no se pide |
| D5 | Reglas de puja | Primera puja ≥ precio inicial; las siguientes ≥ puja más alta + incremento mínimo; el vendedor no puja en su subasta; quien ya va ganando no se supera a sí mismo | Versión simplificada de las reglas de eBay |
| D6 | Puja automática (*proxy bidding*) de eBay, precio de reserva, «Cómpralo ya» | **Fuera de alcance** (se documentan como posibles ampliaciones) | Se pidió «solo el apartado de subastas», con los elementos de A4–A7 |
| D7 | Dinero | Enteros en **centavos** (`BIGINT`) | Exacto y portable entre PostgreSQL y SQLite (SQLite guarda `DECIMAL` como coma flotante) |
| D8 | Fechas | Milisegundos desde 1970 (`BIGINT`), hora del **servidor** | Portable; una sola fuente de la hora, el servidor |
| D9 | Claves primarias | El servidor calcula `MAX(id)+1` **dentro de la transacción** | DBComponent no expone claves generadas, y `SERIAL` (PostgreSQL) frente a `AUTOINCREMENT` (SQLite) no es portable |
| D10 | Concurrencia | El servidor **serializa** el acceso a la base: un único `MotorSubastas` sincronizado | DBComponent usa **una conexión por instancia**; dos transacciones simultáneas sobre una conexión se mezclarían. Es justamente un punto donde se «pone a prueba» el componente |
| D11 | Avisos en vivo | El servidor **envía eventos** (nueva puja, subasta creada o cerrada) por el mismo socket | Así se ve la subasta en tiempo real, como en eBay, sin que el cliente consulte sin parar |
| D12 | ¿Dónde vive el código? | Tres módulos nuevos en el mismo proyecto Maven | Reutiliza la construcción, el wrapper y las pruebas existentes |

### 1.3 Arquitectura

```mermaid
flowchart LR
  subgraph Cliente["subastas-cliente (Swing)"]
    GUI[VentanaCliente] --> CS["ClienteSubastas<br/>implements ServicioSubastas"]
  end
  subgraph Protocolo["subastas-protocolo (contratos)"]
    SS[["ServicioSubastas<br/>(interfaz)"]]
    DTO[DTOs + CodecProtocolo]
  end
  subgraph Servidor["subastas-servidor"]
    RED[ServidorSubastas<br/>ServerSocket] --> SES["SesionSubastas<br/>implements ServicioSubastas"]
    SES --> MOT[MotorSubastas<br/>reglas de negocio]
    MOT --> REP[RepositorioSubastas]
    CIE[CierreAutomatico] --> MOT
  end
  CS -- "TCP · JSON por línea" --> RED
  REP --> API[["DBComponent<br/>(API pública)"]]
  API --> BD[(PostgreSQL / SQLite)]
  CS -.-> SS
  SES -.-> SS
```

**Reglas de dependencia** (se comprobarán con pruebas de arquitectura):

- `subastas-protocolo` no depende de nada del proyecto: solo Java y Jackson.
- `subastas-cliente` depende solo del protocolo. **No conoce DBComponent, ni JDBC, ni el servidor.**
- `subastas-servidor` usa DBComponent **solo por su API pública** (`com.dbcomponent.api`). La
  fábrica `DBComponentFactory` solo aparece en la raíz de composición (`ServidorApp`).
- Swing solo aparece en los paquetes `ui` de cliente y servidor.

El contrato `ServicioSubastas` tiene **dos implementaciones** (polimorfismo):
`ClienteSubastas` (lo envía por el socket) y `SesionSubastas` (lo ejecuta en el servidor). Las
mismas pruebas de contrato se ejecutan contra las dos.

### 1.4 Modelo de datos

```mermaid
erDiagram
  USUARIOS ||--o{ SUBASTAS : "vende"
  USUARIOS ||--o{ PUJAS : "realiza"
  SUBASTAS ||--o{ PUJAS : "recibe"
  USUARIOS |o--o{ SUBASTAS : "gana"
  USUARIOS {
    BIGINT id PK
    VARCHAR nombre UK
    BIGINT creado_en
  }
  SUBASTAS {
    BIGINT id PK
    VARCHAR titulo
    VARCHAR descripcion
    BIGINT vendedor_id FK
    BIGINT precio_inicial "centavos"
    BIGINT incremento_minimo "centavos"
    BIGINT fecha_inicio "ms"
    BIGINT fecha_cierre "ms"
    VARCHAR estado "ABIERTA | CERRADA"
    BIGINT ganador_id FK "nulo hasta el cierre"
  }
  PUJAS {
    BIGINT id PK
    BIGINT subasta_id FK
    BIGINT usuario_id FK
    BIGINT monto "centavos"
    BIGINT fecha "ms"
  }
```

**Relaciones**

| Relación | Cardinalidad | Clave foránea |
|----------|--------------|---------------|
| Un usuario **vende** muchas subastas | 1 : N | `subastas.vendedor_id → usuarios.id` |
| Un usuario **realiza** muchas pujas | 1 : N | `pujas.usuario_id → usuarios.id` |
| Una subasta **recibe** muchas pujas | 1 : N | `pujas.subasta_id → subastas.id` |
| Un usuario **gana** muchas subastas (una subasta tiene 0 o 1 ganador) | 1 : N, opcional | `subastas.ganador_id → usuarios.id` |

**Sin datos redundantes (3FN):** la puja más alta, el mejor postor y el número de pujas **no se
guardan**: se calculan con SQL (`MAX`, `COUNT`, `ORDER BY … LIMIT 1`). Solo `ganador_id` se fija
al cerrar, porque es el resultado oficial de la subasta.

### 1.5 Protocolo (TCP, un JSON por línea)

Tres tipos de mensaje:

```text
Petición  (cliente → servidor)  {"id":7,"op":"PUJAR","datos":{"subastaId":3,"monto":2600}}
Respuesta (servidor → cliente)  {"id":7,"ok":true,"datos":{...}}
                                {"id":7,"ok":false,"error":{"codigo":"PUJA_INSUFICIENTE","mensaje":"..."}}
Evento    (servidor → todos)    {"evento":"NUEVA_PUJA","datos":{...}}
```

| Operación | Datos | Devuelve | Requisito |
|-----------|-------|----------|-----------|
| `INICIAR_SESION` | `nombre` | usuario | RF2 |
| `LISTAR_SUBASTAS` | — | lista de resúmenes | RF4 |
| `VER_SUBASTA` | `subastaId` | detalle con pujas | RF4 |
| `CREAR_SUBASTA` | título, descripción, precio, incremento, duración | resumen | RF3 |
| `PUJAR` | `subastaId`, `monto` | puja registrada | RF5 |
| `MONTO_MAS_ALTO` | `subastaId` | monto, postor, nº de pujas | RF6 |
| `GANADOR` | `subastaId` | estado, ganador, monto final | RF7 |
| `CIERRE` | `subastaId` | fecha de cierre, hora del servidor, abierta | RF8 |
| `CERRAR_SESION` | — | — | RF1 |

Errores con código: `NO_IDENTIFICADO`, `DATOS_INVALIDOS`, `SUBASTA_NO_EXISTE`,
`SUBASTA_CERRADA`, `PUJA_INSUFICIENTE`, `PUJA_PROPIA`, `YA_VA_GANANDO`, `ERROR_SERVIDOR`.
El cliente los recibe como la misma excepción Java (`SubastaException`) que lanzó el servidor.

### 1.6 Uso de DBComponent (lo que se pone a prueba)

| Función de DBComponent | Uso en el servidor de subastas |
|------------------------|--------------------------------|
| Conectar / desconectar | Al iniciar y detener el servidor (PostgreSQL o SQLite) |
| Named Queries (`Queries.json`) | Todas las sentencias del servidor tienen nombre, en un `Queries.json` propio |
| Consultas parametrizadas | Cada valor que llega por el socket viaja como parámetro (sin inyección de SQL) |
| Transacciones | Pujar, crear subasta y cerrar subasta son atómicos (`executeInTransaction`) |
| Modelo de datos (`Model.yml`) | Describe las 3 tablas; al arrancar se valida |
| Metadatos | Al arrancar se compara `Model.yml` con las tablas reales (`describeTable`) para verificar el esquema |

---

## Registro de etapas

Cada etapa se desarrolla en la rama `pruebas`, se verifica con pruebas automáticas y se anota aquí
antes de pasar a la siguiente.

### Etapas 0-1 — Audios, requisitos y diseño ✅

- Transcripción automática de los dos audios (Whisper *small*, sin conexión) e interpretación
  punto por punto (secciones anteriores).
- Requisitos RF1–RF12, decisiones D1–D12, arquitectura, modelo de datos y protocolo.
- Commit: *«Subastas, etapas 0-1: transcripción de los audios, requisitos y diseño»*.

### Etapa 2 — Contratos y protocolo (`subastas-protocolo`) ✅

**Qué se hizo.** Módulo compartido por el servidor y el cliente, sin base de datos ni interfaz:

| Pieza | Para qué |
|-------|----------|
| `ServicioSubastas` | Contrato: las 9 operaciones del simulacro. Lo implementan la sesión del servidor y el cliente remoto (polimorfismo) |
| `modelo/*` | Datos que viajan: `Usuario`, `ResumenSubasta`, `DetalleSubasta`, `Puja`, `OfertaMaxima`, `ResultadoSubasta`, `EstadoCierre`, `NuevaSubasta` (con sus validaciones) |
| `mensajes/Mensaje` | Un único formato para petición, respuesta y evento |
| `mensajes/CodecProtocolo` | JSON estricto (rechaza campos desconocidos y valores nulos en números) |
| `mensajes/CanalMensajes` | Un JSON por línea sobre el socket, UTF-8, con límite de 256 KB por línea |
| `SubastaException` + `CodigoError` | El error lanzado en el servidor llega al cliente con el mismo código |
| `Dinero` | Montos en centavos (`long`): sin errores de redondeo de `double` |

**Verificación.** 10 pruebas (`ProtocoloTest`): ida y vuelta del JSON, caracteres especiales,
mensajes no válidos, validaciones, dinero, un canal real por socket y el límite de tamaño.

### Etapa 3 — Servidor (`subastas-servidor`) ✅

**Qué se hizo.** El servidor, en capas que solo se comunican hacia abajo:

| Paquete | Clases | Responsabilidad |
|---------|--------|-----------------|
| `datos` | `Queries.json`, `Model.yml`, `RepositorioSubastas`, `EsquemaSubastas` | Todo el SQL (consultas con nombre de DBComponent); crear el esquema y **verificarlo** contra `Model.yml` con los metadatos del componente |
| `negocio` | `MotorSubastas`, `SesionSubastas`, `CierreAutomatico` | Reglas de las subastas, sesión de cada cliente (implementa `ServicioSubastas`) y cierre de las subastas vencidas cada 250 ms |
| `red` | `ServidorSubastas`, `ConexionCliente`, `Despachador` | Socket TCP, un hilo por cliente, traducción petición → contrato → respuesta, difusión de eventos |
| `ui` | `VentanaServidor` | Ventana Swing: configuración, iniciar/detener, subastas en vivo, clientes, tráfico JSON y registro |
| (raíz) | `Arranque`, `ServidorEnMarcha`, `ServidorApp` | **Único** lugar que crea DBComponent (`DBComponentFactory`); punto de entrada con ventana o `--consola` |

**Reglas implementadas** (cada una con su prueba): primera puja ≥ precio inicial; las siguientes
≥ puja más alta + incremento mínimo; el vendedor no puja en su subasta (`PUJA_PROPIA`); quien va
ganando no se supera a sí mismo (`YA_VA_GANANDO`); después de la hora de cierre no se admiten pujas
aunque el cierre automático aún no haya pasado (`SUBASTA_CERRADA`); al cerrar gana la puja más alta
(no puede haber empate porque cada puja supera a la anterior); sin pujas cierra sin ganador.

**Decisiones tomadas durante la etapa.**

| Decisión | Motivo |
|----------|--------|
| Todo acceso a la base pasa por un único cerrojo en `MotorSubastas` | DBComponent usa **una conexión por instancia** y la transacción pertenece a la conexión: dos pujas simultáneas mezclarían sus transacciones. Con el cerrojo cada puja ve el estado real (probado con 8 hilos y con 6 clientes por red) |
| Los eventos se envían después del `commit` y fuera del cerrojo | Un cliente no debe enterarse de algo que luego se deshace, y un cliente lento no debe frenar a los demás |
| La hora viene de un `Clock` inyectado | Las pruebas avanzan el reloj y prueban el cierre sin esperar minutos |
| Las pruebas de PostgreSQL usan otra base (`subastas_test`) | Las pruebas de DBComponent ya usan una tabla `usuarios` en `dbcomponent_test`; compartir la base las haría chocar |
| El modo consola usa `>>` / `<<` en lugar de flechas Unicode | En consolas sin UTF-8 las flechas salían como `?` |

**Verificación.** `./mvnw -pl subastas-servidor install` con PostgreSQL activo: **68 pruebas, 0
fallos, 0 omitidas**.

| Prueba | Pruebas | Qué demuestra |
|--------|---------|---------------|
| `SQLiteMotorSubastasTest` / `PostgreSQLMotorSubastasTest` | 22 + 22 | Las **mismas** reglas pasan en los dos gestores: el servidor no depende del gestor gracias a DBComponent. Incluye usuarios, validaciones, todas las reglas de puja, cierre, ganador, eventos, concurrencia y persistencia tras reconectar |
| `EsquemaSubastasTest` | 4 | En SQLite y PostgreSQL, las tablas creadas coinciden con `Model.yml` (columnas, nulos, claves primarias y foráneas) y un modelo distinto se detecta |
| `DespachadorTest` | 4 | Cada operación llega al método correcto del contrato; los errores viajan con su código |
| `ServidorSubastasTest` | 7 | Servidor completo por sockets reales: flujo entre dos clientes con eventos y cierre automático, sesión obligatoria, JSON mal formado, acentos y emojis, puerto ocupado, 6 clientes pujando a la vez |
| `ArquitecturaServidorTest` | 7 | Solo se usa la API pública de DBComponent; la fábrica solo en `Arranque`; sin JDBC ni drivers; sin SQL en el código Java; Swing solo en la ventana; las capas no se saltan |
| `ServidorAppTest` | 2 | Opciones del modo consola |

**Prueba de que la prueba de arquitectura funciona.** Se metieron a propósito cuatro violaciones
(`java.sql.Connection`, `DBComponentFactory` y `JOptionPane` en `MotorSubastas`;
`RepositorioSubastas` en el `Despachador`). La prueba falló en 5 reglas señalando cada archivo, y
después se deshicieron los cambios.

**Hallazgos y correcciones.**

1. *Orden del historial de pujas.* Dos pruebas esperaban las pujas de la más antigua a la más
   reciente, pero el diseño (`DetalleSubasta`) las define de la más reciente a la más antigua, como
   el historial de eBay. El error estaba en las pruebas, no en el servidor: se corrigieron.
2. *Mensajes repetidos en el registro.* «Servidor detenido.» y el cierre de cada subasta se
   anotaban dos veces (por el monitor y por la ventana o la consola). Ahora se anotan una vez.
3. *Detalles visuales.* El puerto se mostraba como «5,097» (separador de miles) y algunas columnas
   se cortaban; se corrigió el formato y los anchos.

**Prueba manual.** Con el JAR (`java -jar subastas-servidor/target/subastas-servidor.jar --consola
--trafico`) un cliente escrito en Python, que solo conoce el protocolo, inició sesión, creó una
subasta, recibió el evento y cerró sesión. En la ventana, tres clientes simulados crearon tres
subastas, pujaron (una puja fue rechazada por insuficiente) y una subasta de 12 s se cerró sola con
su ganador:

![Subastas en vivo](capturas/servidor-1-subastas.png)

![Tráfico JSON: se ve la puja rechazada con PUJA_INSUFICIENTE](capturas/servidor-3-trafico.png)

![Registro de sucesos](capturas/servidor-4-registro.png)

**Cómo ejecutarlo.**

```bash
./mvnw -pl subastas-servidor -am package -DskipTests
java -jar subastas-servidor/target/subastas-servidor.jar                     # con ventana
java -jar subastas-servidor/target/subastas-servidor.jar --consola --trafico # sin ventana, SQLite
java -jar subastas-servidor/target/subastas-servidor.jar --consola --bd postgresql \
     --host localhost --base subastas --usuario postgres --clave secreta
```

### Etapa 4 — Cliente (`subastas-cliente`) ✅

**Qué se hizo.** El cliente solo habla el protocolo: no conoce la base de datos, ni DBComponent, ni
el código del servidor.

| Paquete | Clases | Responsabilidad |
|---------|--------|-----------------|
| `red` | `ClienteSubastas` | Implementa el **mismo contrato** `ServicioSubastas` que la sesión del servidor, pero cada llamada viaja como JSON por el socket (*proxy*). Un hilo lector entrega cada respuesta a quien la espera (por su `id`) y reparte los eventos desde otro hilo. Si el servidor responde con error, relanza la misma `SubastaException` con el mismo código |
| `simulacion` | `SimuladorPostores` | N postores automáticos con sesión propia que compiten a la vez; cada uno tiene un presupuesto por subasta para que las subastas terminen. **Solo conoce el contrato**: funciona igual por red que con sesiones locales |
| `ui` | `VentanaCliente`, `ModeloTablaSubastas`, `DialogoNuevaSubasta` | Conexión, subastas en vivo, detalle con cuenta regresiva, pujar, publicar, las tres consultas que piden los audios (monto más alto, ganador, cierre), postores automáticos, actividad y tráfico JSON |
| (raíz) | `ClienteApp` | Ventana, o `--simular N` sin ventana |

**Decisiones tomadas durante la etapa.**

| Decisión | Motivo |
|----------|--------|
| Los eventos se reparten en un hilo distinto del lector | Un oyente puede llamar al servidor dentro del aviso (la ventana recarga el detalle); si el aviso corriera en el hilo lector, la respuesta nunca se leería y el cliente se bloquearía. Hay una prueba para esto |
| La cuenta regresiva usa la **hora del servidor** | Al ver una subasta se consulta `CIERRE`, que trae la hora del servidor; con ella se calcula el desfase con el reloj local. Así el tiempo restante es correcto aunque el reloj del PC esté adelantado o atrasado |
| `cerrarSesion()` por el usuario no avisa de «conexión perdida» | Solo una caída inesperada del servidor debe mostrarse como error |
| El cliente valida `NuevaSubasta` antes de enviarla | Respuesta inmediata al usuario; el servidor vuelve a validar (nunca se confía en el cliente) |
| `subastas-servidor` es solo dependencia de **prueba** | Las pruebas de extremo a extremo arrancan un servidor real, pero el JAR del cliente no lo incluye: pesa 2,4 MB frente a 16 MB del servidor (que lleva DBComponent y los drivers) |

**Verificación.** `./mvnw -pl subastas-cliente install`: **31 pruebas, 0 fallos**.

| Prueba | Pruebas | Qué demuestra |
|--------|---------|---------------|
| `ContratoSesionLocalTest` / `ContratoClienteRemotoTest` | 6 + 6 | Las **mismas** pruebas del contrato pasan con la sesión local y con el cliente por socket: mismos resultados y mismos códigos de error (polimorfismo real) |
| `ClienteSubastasTest` | 8 | Eventos en orden a todos los clientes, oyente que llama al servidor sin bloquear, tráfico, 200 llamadas simultáneas desde un mismo cliente (cada una recibe su respuesta), servidor caído → aviso y `SIN_CONEXION`, puerto sin servidor |
| `SimuladorPostoresTest` | 4 | 5 postores compitiendo por red y con sesiones locales: cada puja supera a la anterior en el incremento y nadie se supera a sí mismo |
| `ArquitecturaClienteTest` | 5 | Sin DBComponent, JDBC ni código del servidor; el servidor solo en `<scope>test</scope>`; Swing solo en la ventana; el simulador no conoce la red concreta |
| `ModeloTablaSubastasTest` | 2 | Formato del tiempo restante y actualización de filas por eventos |

**Prueba de que las reglas de dependencias funcionan.** Se metió `import com.subastas.servidor…` en
el simulador: **ni siquiera compila** (el servidor no está en el classpath del código del cliente).
Se metieron `java.sql.Connection`, `javax.swing.JTable` y `ClienteSubastas` en el simulador: la
prueba de arquitectura falló en 3 reglas señalando cada uno. Después se deshicieron los cambios.

**Hallazgos y correcciones.**

1. *Barra de conexión.* El botón «Simular postores» bajaba a una segunda línea y se cortaba; la
   barra se dividió en conexión (izquierda) y acciones (derecha).
2. *Columnas cortadas* en la tabla («Vende…», «Puj…»): se ampliaron el panel y los anchos.
3. *Actividad duplicada.* Cada puja del simulador aparecía dos veces (registro del simulador y
   evento del servidor). En la ventana solo se anotan los eventos; en consola se mantiene todo.
4. *Estado desactualizado.* Al detener los postores la barra seguía diciendo «pujando»; ahora lo
   indica.
5. *Consola sin UTF-8.* En una consola configurada en ASCII los acentos y comillas « » salen como
   `?` (igual que en el servidor). Es la configuración de la consola, no un error del programa: en
   Windows y en terminales UTF-8 se ven bien.

**Prueba manual.** Con el servidor en marcha (SQLite), dos clientes por código publicaron tres
subastas; en la ventana, *ana* se conectó, pujó en el reloj, recibió en vivo la puja de *rosa*,
intentó pujar $15 (rechazado: `PUJA_INSUFICIENTE`, la mínima era $140) y consultó el monto más alto.
Luego lanzó 4 postores automáticos: 42 pujas aceptadas y 2 rechazadas (alguien se adelantó), y el
reloj de 22 s se cerró solo con su ganador.

![Pujando: historial, consulta y una puja rechazada](capturas/cliente-1-pujando.png)

![Postores automáticos compitiendo](capturas/cliente-2-simulador.png)

![Subasta cerrada con su ganador](capturas/cliente-3-ganador.png)

![Tráfico JSON visto desde el cliente](capturas/cliente-5-trafico.png)

![Publicar una subasta](capturas/cliente-6-nueva.png)

**Cómo ejecutarlo.**

```bash
./mvnw -pl subastas-cliente -am package -DskipTests
java -jar subastas-cliente/target/subastas-cliente.jar --host localhost --puerto 5050 --usuario ana
java -jar subastas-cliente/target/subastas-cliente.jar --simular 5 --host localhost --puerto 5050
```

### Etapa 5 — Verificación completa e integración ✅

**Construcción completa desde cero** (`./mvnw clean install`, con PostgreSQL activo):

| Módulo | Pruebas | Fallos | Omitidas |
|--------|--------:|-------:|---------:|
| `dbcomponent-core` (el componente, sin cambios) | 107 | 0 | 0 |
| `dbcomponent-gui` (sin cambios) | 5 | 0 | 0 |
| `subastas-protocolo` | 10 | 0 | 0 |
| `subastas-servidor` | 68 | 0 | 0 |
| `subastas-cliente` | 31 | 0 | 0 |
| **Total** | **221** | **0** | **0** |

Las pruebas del servidor y del cliente (las que usan hilos, sockets y tiempos) se repitieron tres
veces más, sin ningún fallo. El código de DBComponent **no se modificó**: el simulacro lo usa tal
cual, como lo usaría cualquier otra aplicación (`git diff` de `dbcomponent-core` y
`dbcomponent-gui` vacío; en el `pom.xml` padre solo se añadieron los tres módulos).

#### Trazabilidad de requisitos

| Requisito | Dónde se implementa | Dónde se prueba |
|-----------|---------------------|-----------------|
| RF1 Sockets TCP, varios clientes | `ServidorSubastas`, `ConexionCliente`, `ClienteSubastas`, `CanalMensajes` | `ServidorSubastasTest` (6 clientes a la vez), `ClienteSubastasTest`, `ProtocoloTest` (canal real) |
| RF2 Identificarse | `MotorSubastas.iniciarSesion`, `SesionSubastas` (`NO_IDENTIFICADO`) | `AbstractMotorSubastasTest`, contrato `sinIniciarSesionNoSePuedeOperar` |
| RF3 Publicar subasta | `crearSubasta`, `NuevaSubasta.validar`, `DialogoNuevaSubasta` | motor y contrato `publicarConsultarYPujar`, `rechazaSubastasConDatosNoValidos` |
| RF4 Lista y detalle con historial | `listarSubastas`, `verSubasta`, tabla y panel de detalle | motor `elDetalleMuestraTodasLasPujas…`, contrato |
| RF5 Pujar | `MotorSubastas.pujar` (en transacción) | 6 pruebas de reglas en cada gestor, concurrencia con 8 hilos y por red |
| RF6 Puja más alta | `consultarMontoMasAlto` / `MONTO_MAS_ALTO`, botón «Monto más alto» | `montoMasAltoSinPujasYConPujas`, contrato |
| RF7 Ganador | `consultarGanador` / `GANADOR`, botón «Ganador» | `alVencerSeCierraYGanaLaPujaMasAlta`, `unaSubastaSinPujasCierraSinGanador`, contrato |
| RF8 Cuándo cierra | `consultarCierre` / `CIERRE`, cuenta regresiva con la hora del servidor | `cierreInformaElTiempoRestante…`, contrato |
| RF9 Cierre automático, sin pujas después | `CierreAutomatico` (cada 250 ms) y la comprobación de la hora en `pujar` | `despuesDeLaHoraDeCierreNoSeAdmitenPujas`, `soloSeCierranLasSubastasVencidas`, flujo completo por sockets |
| RF10 Contrato Java | `ServicioSubastas` con dos implementaciones (`SesionSubastas`, `ClienteSubastas`) | `ContratoSesionLocalTest` y `ContratoClienteRemotoTest`: mismas pruebas, mismos resultados |
| RF11 GUI de cliente y servidor | `VentanaCliente`, `VentanaServidor` (clientes conectados y tráfico) | prueba manual con capturas; `ModeloTablaSubastasTest` |
| RF12 Persistencia con DBComponent (PostgreSQL o SQLite) | `datos/*` con `Queries.json` y `Model.yml`; `Arranque` | cada prueba del motor y del esquema corre en los **dos** gestores; `losDatosSobrevivenAUnaReconexion`; `ArquitecturaServidorTest` |

#### Lo que el simulacro demostró de DBComponent

El objetivo era **poner a prueba el componente** en una aplicación real. Resultado:

| Aspecto | Resultado |
|---------|-----------|
| Independencia del gestor | Las mismas 22 pruebas de reglas y las 4 del esquema pasan en SQLite y en PostgreSQL **sin una línea de código distinta**: solo cambia la `ConnectionConfig` |
| Named Queries | Las 20 sentencias del servidor están en `Queries.json`; ninguna en el código Java (lo comprueba una prueba) |
| Consultas parametrizadas | Todo lo que llega por el socket viaja como parámetro; títulos con comillas, barras, acentos y emojis se guardan intactos |
| Transacciones | Crear, pujar y cerrar son atómicos con `executeInTransaction`; una puja rechazada no deja rastro ni genera aviso |
| Modelo de datos y metadatos | Al arrancar, el esquema real se compara con `Model.yml` usando `describeTable` (columnas, nulos, claves primarias y foráneas); un modelo distinto se detecta |
| Desacoplamiento | El servidor solo usa `com.dbcomponent.api`; la fábrica aparece en un único archivo (`Arranque`); el cliente no tiene la base de datos ni en su JAR |

**Límites del componente encontrados (y cómo se resolvieron sin modificarlo):**

1. **Una conexión por instancia.** Una transacción pertenece a la conexión, así que dos clientes
   pujando a la vez mezclarían sus transacciones. El servidor serializa el acceso con un cerrojo
   (D10). Para muchos usuarios, una mejora natural del componente sería un *pool* de conexiones.
2. **No devuelve las claves generadas.** Los ids se calculan con `MAX(id)+1` dentro de la
   transacción (D9), lo que además es portable entre gestores.
3. **Los tipos numéricos dependen del driver** (`Integer` en uno, `Long` en otro para la misma
   columna). El servidor los normaliza en un solo lugar (`Valores`).
4. **SQLite informa las claves primarias no enteras como anulables.** La verificación del esquema
   no compara la nulabilidad de las columnas de clave primaria.

#### Ramas

| Rama | Estado |
|------|--------|
| `pruebas` | Todo el desarrollo, etapa por etapa |
| `producto-final` | Recibe `pruebas` solo después de esta verificación completa |
| `correcciones` | Se actualiza al producto final, como punto de partida para corregir errores que aparezcan después de la entrega |

#### Demostración completa (cómo presentarlo)

```bash
./mvnw -DskipTests package
# 1. Servidor con ventana: elegir SQLite o PostgreSQL y pulsar «Iniciar servidor».
java -jar subastas-servidor/target/subastas-servidor.jar
# 2. Dos o más clientes (en otras terminales u otros PC de la red, con la IP del servidor).
java -jar subastas-cliente/target/subastas-cliente.jar --usuario ana
java -jar subastas-cliente/target/subastas-cliente.jar --usuario luis
# 3. (Opcional) Postores automáticos para ver competencia en vivo.
java -jar subastas-cliente/target/subastas-cliente.jar --simular 5
```

Guion sugerido: *ana* publica una subasta de 1 minuto → *luis* puja y *ana* lo ve al instante →
se intenta una puja baja (error `PUJA_INSUFICIENTE`) → consultar monto más alto, ganador y cierre →
mostrar en el servidor los clientes conectados y el tráfico JSON → esperar el cierre automático y
consultar el ganador → detener el servidor, volver a iniciarlo y comprobar que los datos siguen ahí.

