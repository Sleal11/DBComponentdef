# Plataforma de subastas en tiempo real: guía completa y cómo defenderla

Este documento explica **qué hace el proyecto, cómo está organizado, qué hace cada archivo** y
**cómo defenderlo** frente al profesor. Está escrito para leerse de arriba a abajo antes de la
defensa.

---

## 1. Qué es en una frase

Es una **plataforma de subastas al estilo eBay, cliente-servidor por sockets**, que **pone a
prueba nuestro DBComponent**. El servidor guarda todo en PostgreSQL, con el modelo
`subastas_tiempo_real.sql` que nos dieron, y lo hace **solo a través de DBComponent**. Varios
clientes JavaFX se conectan a la vez, pujan y reciben en vivo las pujas de los demás.

## 2. Cómo ejecutarlo (para la demo)

Requisitos: JDK 17 o superior y PostgreSQL (con pgAdmin o sin él).

```bash
# 1) Compilar todo (desde la raíz del repositorio)
./mvnw -DskipTests install          # en Windows: .\mvnw.cmd -DskipTests install

# 2) Datos de conexión (si no son los valores por defecto postgres/postgres)
#    PowerShell:  $env:SUBASTAS_BD_USUARIO="postgres"; $env:SUBASTAS_BD_CLAVE="tu_clave"
#    Linux/Mac:   export SUBASTAS_BD_USUARIO=postgres SUBASTAS_BD_CLAVE=tu_clave

# 3) Servidor (desde la carpeta servidor-subastas, porque ahí está config/)
cd servidor-subastas
java -jar target/subastas-servidor.jar

# 4) Uno o varios clientes (otra terminal, también en servidor-subastas)
java -jar target/subastas-cliente.jar
```

**No hace falta crear la base a mano.** Al arrancar, el servidor:

1. intenta conectarse a `subastas_tiempo_real`;
2. si no existe, se conecta a `postgres` y ejecuta el `CREATE DATABASE` del script;
3. si faltan las tablas, ejecuta el resto del script (extensión `pgcrypto`, 10 tablas y 12
   índices) dentro de una transacción;
4. si la tabla `categories` está vacía, carga `datos_iniciales.sql` (6 categorías y 11
   subcategorías);
5. carga las 45 consultas con nombre de `queries_subastas.json`.

En la consola se ve, por ejemplo:

```
[04:05:48] No se pudo abrir «subastas_tiempo_real»; se intentará crearla.
[04:05:48] Base de datos creada y conectada: postgresql://localhost:5432/subastas_tiempo_real
[04:05:48] Script subastas_tiempo_real.sql ejecutado: 23 sentencias.
[04:05:48] Datos iniciales cargados (categorías).
[04:05:48] Consultas con nombre cargadas: 45
[04:05:48] Servidor de subastas escuchando en el puerto 5000
```

### Guion sugerido para la demo (5 minutos)

1. Arrancar el servidor y mostrar en la consola que creó la base y ejecutó el script.
2. Abrir **dos clientes**. En cada uno, pulsar *Conectar*, escribir usuario, contraseña, correo
   y nombre, y luego *Registrarse* e *Iniciar sesión*. Escribir 1000 en «monto» y pulsar
   *Recargar saldo*.
3. Cliente A pulsa *Publicar subasta* (empieza en 0 minutos y dura 3 minutos).
4. Cliente B la selecciona en la tabla y puja. **En el cliente A aparece la puja en «Eventos en
   vivo»** sin refrescar nada.
5. Cliente A configura una *Puja automática* con un máximo alto. Cuando B vuelve a pujar, el
   sistema responde solo por A: es el *proxy bidding* de eBay.
6. Pulsar *Iniciar simulador*: 4 bots, cada uno con su propio socket, pujan cada 3 segundos.
   Esto pone a prueba la concurrencia.
7. Esperar el cierre: el ganador recibe la notificación «¡Ganaste…!» y pulsa *Pagar*. Mostrar
   *Pagos* (referencia `PAY-…`, comisión del 5 %) y en pgAdmin las tablas `bids`,
   `payments_transactions` y `auction_status_history`.

---

## 3. Arquitectura

```
┌──────────── Cliente JavaFX (subastas.cliente) ───────────┐
│ AppClienteFX ──usa──► ServicioSubastas (contrato)        │
│                         ▲ implementa                     │
│                 ClienteSocketSubastas ── JSON por socket ┼──┐
└──────────────────────────────────────────────────────────┘  │ una línea JSON
                                                              │ por mensaje
┌──────────── Servidor (subastas.servidor) ────────────────┐  │
│ ServidorSubastas ─► ManejadorCliente (1 hilo por cliente)◄┼──┘
│        DespachadorSolicitudes ─► SesionCliente           │
│                                  (implementa el contrato) │
│                                        │                  │
│                            ManejadorContratoBD            │
│               (synchronized + 1 transacción por operación)│
│                                        │                  │
│        reglas: ReglasUsuarios, ReglasSubastas, ReglasPujas,│
│                ReglasCierre, ReglasPagos, ReglasSeguimiento│
│                                        │ Operacion         │
│                                        ▼                   │
│                 DBComponent (API: QueryOperations)         │
│   BusEventos ◄── eventos tras el commit                    │
│   PlanificadorSubastas: cada 1 s activa / avisa / cierra   │
└────────────────────────────────────────┬──────────────────┘
                                         ▼
                         PostgreSQL: subastas_tiempo_real
```

**Idea clave para defender:** el contrato `ServicioSubastas` tiene **dos implementaciones que
no se conocen entre sí**:

- `SesionCliente`, en el servidor, aplica las reglas y guarda en la base;
- `ClienteSocketSubastas`, en el cliente, convierte cada llamada en JSON y la envía por el
  socket.

La ventana JavaFX solo conoce el contrato y nunca ve SQL ni la base de datos (lo comprueba
`ArquitecturaTest`).

### Recorrido de una puja (de punta a punta)

1. El usuario pulsa *Pujar* y `AppClienteFX` llama a `servicio.pujar(id, monto)` en un hilo
   aparte, para que la ventana no se congele.
2. `ClienteSocketSubastas` arma `Solicitud(PUJAR, {idSubasta, monto}, idSolicitud)`, la
   convierte a JSON con `ProtocoloJson` y la escribe como una línea. Luego espera un
   `CompletableFuture` asociado a ese `idSolicitud`.
3. En el servidor, `ManejadorCliente` lee la línea y `DespachadorSolicitudes` la traduce en
   `sesion.pujar(...)`.
4. `SesionCliente` le añade **el usuario de la sesión** (el cliente no envía su id, así que no
   puede pujar en nombre de otro) y llama a `ManejadorContratoBD.pujar(usuario, …)`.
5. `ManejadorContratoBD` (synchronized) abre **una transacción de DBComponent** y llama a
   `ReglasPujas.pujar`, que:
   - valida las reglas;
   - inserta en `bids`;
   - actualiza `auctions.current_price`;
   - notifica al postor que fue superado;
   - ejecuta el duelo de pujas automáticas.
6. Si todo sale bien se hace **commit** y solo entonces se publican los eventos: `NUEVA_PUJA` a
   todos y `NOTIFICACION` a quien fue superado. Si algo falla, se hace **rollback** y no se
   anuncia nada.
7. La respuesta vuelve con el mismo `idSolicitud`. En el cliente, el hilo lector completa el
   `CompletableFuture` correcto, y los eventos de otros usuarios llegan por el mismo socket y se
   muestran en «Eventos en vivo».

---

## 4. Explicación de cada archivo

### 4.1 Raíz y construcción

| Archivo | Qué hace |
|---|---|
| `pom.xml` (raíz) | Proyecto Maven padre: módulos `dbcomponent-core`, `dbcomponent-gui` y `servidor-subastas`; versiones comunes (Jackson, JUnit, drivers). |
| `servidor-subastas/pom.xml` | Módulo de las subastas. Depende de `dbcomponent-core`, Jackson y JavaFX 21. Genera dos JAR ejecutables con el *shade plugin*: `subastas-servidor.jar` y `subastas-cliente.jar`. También trae `javafx-maven-plugin` (`mvn javafx:run`) y `exec-maven-plugin` (`mvn exec:java` arranca el servidor). |

### 4.2 `config/`: la base de datos (igual que la carpeta `config/` del proyecto de referencia)

| Archivo | Qué hace |
|---|---|
| `subastas_tiempo_real.sql` | **El script que nos dieron, sin modificar ni una línea**: base, extensión `pgcrypto`, las 10 tablas con sus `CHECK` y 12 índices. El servidor lo ejecuta sentencia por sentencia. |
| `datos_iniciales.sql` | Categorías iniciales (Electrónica › Celulares, etc.). Se ejecuta una sola vez, solo si `categories` está vacía. Está aparte para no tocar el script original. |
| `queries_subastas.json` | **Todo el SQL que usa la aplicación**, como consultas con nombre (`"puja.insertar": "INSERT INTO bids …"`). El código Java nunca escribe SQL: pide `op.actualizar("puja.insertar", …)`. Usa `?` (parámetros, nunca concatenación, así que no hay inyección SQL) y `RETURNING id` para obtener los UUID que genera PostgreSQL. |

Relación de **tablas ↔ código**:

| Tabla | Dónde se usa |
|---|---|
| `users` | `ReglasUsuarios` (registro con hash, login, perfil, saldo), `ReglasPagos` (cobro y abono) |
| `categories` | `ReglasSubastas.categorias()` y validación al publicar; subcategorías con `parent_id` |
| `auctions` | `ReglasSubastas` (publicar, cancelar, listar, detalle), `ReglasPujas` (precio), `ReglasCierre` (estado y ganador) |
| `auction_images` | Se guardan al publicar y se muestran en el detalle |
| `bids` | Cada puja; `is_winning` marca la que va ganando (solo una por subasta) |
| `autobids` | Máximo secreto de cada puja automática (`UNIQUE(auction_id, bidder_id)`, por eso se usa `ON CONFLICT … DO UPDATE`) |
| `watchlist` | Seguir o dejar de seguir; quien puja la sigue automáticamente |
| `notifications` | Los 6 tipos: `outbid`, `won`, `ending_soon`, `auction_closed`, `payment_update`, `system` |
| `payments_transactions` | El pago del ganador, con comisión y referencia única |
| `auction_status_history` | **Cada** cambio de estado: publicada, activada, cerrada, cancelada, con quién y por qué |

### 4.3 `subastas.contrato`: lo que comparten cliente y servidor

| Archivo | Qué hace |
|---|---|
| `ServicioSubastas.java` | **El contrato**: los 23 métodos que un cliente puede usar (usuarios, subastas, pujas, seguimiento, notificaciones, pagos). Todos devuelven `Respuesta`. |
| `AccionContrato.java` | Enum con una acción por método del contrato. Cada acción indica si requiere sesión. |
| `Solicitud.java` | *Record* `(accion, parametros, idSolicitud)`: lo que envía el cliente. |
| `Respuesta.java` | *Record* `(ok, mensaje, datos, idSolicitud)`: lo que contesta el servidor. `datos` es una lista de filas (mapas columna→valor). |
| `EventoServidor.java` | *Record* `(tipoEvento, mensaje, datos)`: aviso en tiempo real que nadie pidió. |
| `TipoEvento.java` | `SUBASTA_CREADA`, `SUBASTA_ACTIVADA`, `NUEVA_PUJA`, `SUBASTA_CERRADA`, `SUBASTA_CANCELADA` (a todos) y `NOTIFICACION` (solo al destinatario). |
| `MensajeProtocolo.java` | Interfaz `sealed`: lo que llega del servidor solo puede ser `Respuesta` o `EventoServidor`, y el compilador lo garantiza. |
| `ProtocoloJson.java` | Convierte los mensajes a y desde JSON con Jackson. **Un mensaje = una línea.** Los decimales se leen como `BigDecimal` exacto. Reconoce un evento porque trae `tipoEvento`. |
| `Parametros.java` | Nombres de los parámetros (`idSubasta`, `monto`…) y lectura segura con mensajes claros. Así cliente y servidor usan exactamente las mismas claves. |
| `DatosSubasta.java` | *Record* con lo que llena el vendedor al publicar; se convierte a y desde parámetros. |

### 4.4 `subastas.servidor`: infraestructura del servidor

| Archivo | Qué hace |
|---|---|
| `ServidorSubastas.java` | `main` del servidor. Prepara la base (`InicializadorBD`), abre el `ServerSocket` (puerto 5000) y atiende cada cliente en un pool de hilos. Arranca el planificador y cierra todo ordenadamente. |
| `ConfiguracionServidor.java` | Lee las variables de entorno `SUBASTAS_PUERTO`, `SUBASTAS_BD_SERVIDOR/PUERTO/NOMBRE/USUARIO/CLAVE` y `SUBASTAS_CONFIG`, y crea el `ConnectionConfig` de DBComponent. |
| `InicializadorBD.java` | Crea la base si falta, ejecuta el script si faltan tablas (en una transacción), carga los datos iniciales y las consultas con nombre. **Es la única clase que usa `DBComponentFactory`.** |
| `ScriptSql.java` | Divide el script en sentencias por `;`, ignorando los que están en comentarios o entre comillas. Separa el `CREATE DATABASE`, que PostgreSQL no permite dentro de una transacción. |
| `ManejadorContratoBD.java` | **Punto único de acceso a la base.** Cada método es `synchronized` y corre en una transacción de DBComponent: si una regla falla hay rollback y una respuesta con el motivo; si todo va bien hay commit y luego se publican los eventos. `procesarVencimientos()` es lo que llama el planificador. La hora viene de un `Clock` inyectable, para que las pruebas controlen el tiempo. |
| `SesionCliente.java` | Implementación del contrato en el servidor, **una por conexión**. Guarda quién inició sesión y se lo pasa al manejador. Sin sesión, las operaciones protegidas responden «Debes iniciar sesión». |
| `DespachadorSolicitudes.java` | Un `switch` que traduce cada `AccionContrato` a la llamada del contrato (el espejo de `ClienteSocketSubastas`). |
| `ManejadorCliente.java` | Hilo de un cliente: lee una línea, la despacha y escribe la respuesta, hasta que el cliente se desconecta. |
| `BusEventos.java` | Reparte los eventos entre las conexiones: `difundir` (a todos) y `enviarA(usuario)` (solo a las conexiones donde ese usuario inició sesión). Escribir en un canal está sincronizado, para que una respuesta y un evento no se mezclen en la misma línea. |
| `PlanificadorSubastas.java` | Cada segundo llama a `procesarVencimientos()`, que activa las subastas programadas, avisa de las que están por terminar y cierra las vencidas. Así las subastas terminan aunque no haya nadie conectado. |

### 4.5 `subastas.servidor.reglas`: las reglas del negocio

| Archivo | Qué hace |
|---|---|
| `Operacion.java` | Contexto de una operación dentro de la transacción. Ejecuta consultas con nombre (`filas`, `fila`, `contar`, `insertar`, `actualizar`), fija **la hora** de la operación y acumula los eventos para enviarlos tras el commit. También guarda notificaciones (`notificar`) y cambios de estado con su historial (`cambiarEstado`). |
| `ReglasUsuarios.java` | Registro, con validación de usuario, correo, contraseña de 6 caracteres o más y duplicados, más una notificación de bienvenida. Además: login, perfil (nunca devuelve el hash) y recarga de saldo, con un máximo de $100,000 por recarga. |
| `ReglasSubastas.java` | Publicar (valida título, descripción, categoría, condición, precios, reserva ≥ inicial, «comprar ya» ≥ inicial y ≥ reserva, tiempos y hasta 5 imágenes), cancelar (solo el vendedor y solo sin pujas), listar con tiempo restante y la ficha de detalle. **La ficha oculta el precio de reserva y solo dice si se alcanzó**, como eBay. |
| `ReglasPujas.java` | Puja manual, «Comprar ya», puja automática y el **duelo de pujas automáticas** (sección 5). También la puja más alta, el ganador y el tiempo restante. |
| `ReglasCierre.java` | Activación por hora, aviso `ending_soon` (una sola vez por usuario y subasta, 5 minutos antes) y cierre: `ended_no_bids`, `ended_reserve_not_met` o `completed` con ganador. Notifica al vendedor, al ganador y a los participantes. |
| `ReglasPagos.java` | El ganador paga el precio final con su saldo; el vendedor recibe el monto menos el **5 % de comisión**. Referencia `PAY-AAAAMMDD-XXXXXXXX`. No permite pagar dos veces ni que pague otra persona. |
| `ReglasSeguimiento.java` | Seguir y dejar de seguir; listar notificaciones y marcarlas como leídas. |
| `Subasta.java`, `Usuario.java` | *Records* con una fila de `auctions` o de `users` ya convertida a tipos de Java (UUID, BigDecimal, LocalDateTime), con ayudas como `exigirActiva()` y `exigirSaldo()`. |
| `EstadoSubasta.java`, `TipoNotificacion.java` | Enums con **exactamente** los valores de los `CHECK` del script (`active`, `completed`…; `outbid`, `won`…). Evitan escribir textos sueltos. |
| `PublicadorEventos.java` | Interfaz «avisa a todos» / «avisa a este usuario». Las reglas no saben nada de sockets: en producción la implementa `BusEventos` y en las pruebas una lista en memoria. |
| `ReglaNegocioException.java` | Error de negocio: su mensaje llega tal cual al usuario y provoca rollback. |
| `Valores.java` | Conversiones (UUID, Timestamp, BigDecimal → JSON) y validaciones: montos positivos con 2 decimales y dentro de `DECIMAL(12,2)`, textos con longitud, id de subasta. |
| `Contrasenas.java` | Hash **PBKDF2-HMAC-SHA256** con sal aleatoria y 120 000 iteraciones, comparado en tiempo constante. En `password_hash` nunca se guarda la contraseña. |

### 4.6 `subastas.cliente`: el cliente JavaFX

| Archivo | Qué hace |
|---|---|
| `AppClienteFX.java` | La ventana, con la misma distribución que el proyecto de referencia: **cabecera** (host, puerto, Conectar y sesión), **panel izquierdo** de operaciones (Cuenta, Subasta seleccionada, Consultas, Vender, Simulador), **tabla central** con columnas que salen de los datos, **eventos en vivo** y **barra de estado**. Cada llamada al servidor va en un hilo aparte y vuelve con `Platform.runLater`. Con cada evento, la tabla se refresca sola. Incluye el diálogo *Publicar subasta*. |
| `ClienteSocketSubastas.java` | Implementación del contrato en el cliente. Envía la `Solicitud` y espera su `Respuesta` con un `CompletableFuture` asociado al `idSolicitud`. Un hilo lector separa respuestas de eventos. |
| `SimuladorSubastas.java` | Bots (`bot1`…`bot4`), **cada uno con su propio socket**, que se registran, recargan saldo y pujan cada pocos segundos en subastas activas. Es la prueba de carga y concurrencia. |
| `Etiquetas.java` | Traduce los nombres de columna en inglés del script (`current_price`) y los estados (`active`) a español para la tabla. |
| `ClienteApp.java` | `main` del JAR del cliente. Es una clase que no extiende `Application`; así el JAR con JavaFX incluido arranca con `java -jar`. |
| `resources/subastas/cliente/cliente.css` | Estilos: cabecera azul, botones ámbar y tabla con encabezados. |

### 4.7 Pruebas (`src/test/java`)

| Archivo | Qué comprueba |
|---|---|
| `ManejadorContratoBDTest` | **16 pruebas contra PostgreSQL real**. Cubren:<ul><li>registro con hash;</li><li>publicación y activación programada;</li><li>reglas de la puja (mínimo, propia subasta, líder, decimales, saldo);</li><li>una puja rechazada no deja rastro ni eventos;</li><li>pujas automáticas (defensa, duelo, empate gana el primero);</li><li>«Comprar ya»;</li><li>cierre (ganador, sin pujas, reserva no alcanzada);</li><li>aviso `ending_soon` una sola vez;</li><li>cancelación;</li><li>pagos con comisión;</li><li>seguimiento y notificaciones.</li></ul>Usa un reloj ajustable para «adelantar el tiempo». |
| `InicializadorBDTest` | Borra la base de prueba, arranca y verifica que **se crea sola** con las 10 tablas, las 17 categorías y las consultas. Al arrancar de nuevo no duplica nada. |
| `ServidorSocketTest` | Punta a punta: servidor real y dos clientes por socket. Sin sesión solo se consulta, y la puja de uno **llega en vivo** al otro. |
| `ProtocoloJsonTest` | JSON en una sola línea, decimales exactos, distinción entre respuesta y evento, viaje de `DatosSubasta` y errores claros. |
| `ScriptSqlTest` | El script se divide en 24 sentencias (1 + 1 + 10 + 12) y se ignoran los `;` en comentarios y comillas. |
| `ArquitecturaTest` | Revisa el código fuente:<ul><li>el contrato no depende de nadie;</li><li>el cliente no importa nada del servidor ni de la base;</li><li>las reglas no conocen sockets ni JavaFX;</li><li>solo el inicializador crea el componente;</li><li>en las reglas no hay SQL suelto.</li></ul> |
| `EntornoPrueba` | Ayudas: configuración de la base `subastas_prueba`, el reloj ajustable y el publicador que graba eventos. |

Las pruebas con base de datos usan las variables `DBCOMP_PG_HOST`, `DBCOMP_PG_USER` y
`DBCOMP_PG_PASSWORD`. Si no están definidas, **se omiten**, y el `BUILD SUCCESS` se mantiene en
cualquier PC.

Resultado de la verificación: **31 pruebas de las subastas y 143 en todo el proyecto, 0 fallos.**

---

## 5. Reglas del negocio (lo que más preguntan)

**Ciclo de vida de una subasta** (cada cambio queda en `auction_status_history`):

```
scheduled ──(llega starts_at)──► active ──(llega ends_at)──► completed              (hay ganador)
    │                             │                       ├─► ended_reserve_not_met (no llegó a la reserva)
    └───────(vendedor, sin pujas)─┴─► cancelled           └─► ended_no_bids         (nadie pujó)
                                  └──(«Comprar ya»)──────────► completed
```

**Una puja es válida si:**

- la subasta está activa y no ha vencido;
- quien puja no es el vendedor;
- quien puja no es el que ya va ganando;
- la puja es al menos el precio inicial (si es la primera) o `precio actual + incremento mínimo`;
- tiene como máximo 2 decimales;
- el saldo de quien puja la cubre.

**Pujas automáticas (proxy bidding de eBay).** Cada usuario guarda un máximo secreto y el
sistema puja por él **lo justo**. En cada ronda:

- el retador es el máximo más fuerte de alguien que **no** va ganando;
- si el líder tiene un máximo mayor, se defiende subiendo a `máximo del retador + incremento`
  (sin pasar de su propio máximo);
- si no, el retador toma la delantera pagando `referencia + incremento`;
- si dos máximos empatan, **gana el que se configuró primero**;
- se repite hasta que nadie puede superar al líder (con un tope de 100 rondas por seguridad).

El máximo efectivo nunca supera el saldo del usuario.

Ejemplo (probado en `dosPujasAutomaticasCompitenYGanaLaMayor`): la subasta empieza en $100 con
incremento de $5. Ana configura un máximo de $200 y Beto uno de $260. Resultado: gana Beto con
**$205** ($200 de Ana + $5), no con $260.

**«Comprar ya»:** solo mientras las pujas no hayan alcanzado ese precio. Cierra la subasta al
instante con ganador.

**Saldo:** es un monedero simulado. Pujar exige tener saldo, como garantía, pero no lo descuenta;
el cobro se hace al **pagar**: el ganador paga el precio final y el vendedor recibe el 95 %.

---

## 6. Concurrencia y consistencia (preguntas técnicas)

- **Dos personas pujan en el mismo instante.** Todos los métodos de `ManejadorContratoBD` son
  `synchronized`. La segunda puja espera y ve el precio que dejó la primera, así que se
  rechaza si ya no supera el mínimo. Además, DBComponent usa una sola conexión, que así nunca
  se comparte a la vez.
- **Qué pasa si algo falla a mitad de una puja.** Toda operación corre en
  `executeInTransaction`: o se guarda todo (puja, precio, notificación) o nada.
- **Se puede anunciar una puja que luego se deshizo?** No. Los eventos se acumulan en
  `Operacion` y se envían **solo después del commit** (lo prueba
  `unaPujaRechazadaNoDejaRastroNiAnunciaEventos`).
- **Cómo sabe el cliente qué respuesta es de qué petición.** Por el `idSolicitud` (un UUID) y
  un `CompletableFuture` por petición. Los eventos no tienen `idSolicitud` y van al oyente.
- **Por qué la ventana no se congela.** Las llamadas van en un hilo de red y los resultados
  vuelven con `Platform.runLater`, porque JavaFX solo permite tocar la interfaz desde su hilo.

---

## 7. Comparación con el proyecto de referencia (el de mi compañero)

| Aspecto | Proyecto de referencia (apuestas) | Este proyecto (subastas) |
|---|---|---|
| Estructura | Un módulo con `contrato`, `servidor` y `cliente` más `config/` | **Igual**: `subastas.contrato`, `subastas.servidor`, `subastas.cliente` y `config/` |
| Mensajes | `Solicitud`, `Respuesta`, `EventoServidor`, `MensajeProtocolo`, `AccionContrato`, `ProtocoloJson` | **Los mismos conceptos**, más `TipoEvento`, `Parametros` y `DatosSubasta` |
| Clases del servidor | `ServidorApuestas`, `ManejadorCliente`, `ManejadorContratoBD`, `BusEventos` | **Las mismas**, más `SesionCliente`, `PlanificadorSubastas`, `InicializadorBD` y las reglas separadas por área |
| Cliente | JavaFX: cabecera, panel de operaciones, tabla y barra de estado, con CSS y simulador | **Igual**, más «Eventos en vivo» |
| Componente de BD | Uno propio dentro del proyecto | **Nuestro DBComponent** (el proyecto que defendimos), usado solo por su API |
| JSON | Gson | Jackson (el mismo que usa DBComponent) |
| Base de datos | Script propio con IDs enteros | **El script entregado**: UUID, `DECIMAL`, `CHECK` y 10 tablas |
| Seguridad | — | Contraseñas con PBKDF2; el usuario sale de la sesión, no del cliente |
| Pruebas | — | 31 pruebas automáticas (reglas, protocolo, socket, arquitectura) |

---

## 8. Preguntas probables del profesor y cómo responderlas

1. **¿Dónde se ve que usan DBComponent?** Toda la persistencia pasa por `InicializadorBD` y
   `Operacion`, que usan `connect`, `executeUpdate`, `listTables`, `executeInTransaction`,
   `loadNamedQueries`, `executeNamedQuery` y `executeNamedUpdate`. En las reglas no hay
   `java.sql` ni SQL suelto (lo verifica `ArquitecturaTest`).
2. **¿Por qué consultas con nombre en un JSON?** Separan el SQL del código Java. Si cambia una
   consulta no se recompila nada, y todo el SQL está en un solo lugar para revisarlo. Además,
   así se demuestra esa función del componente.
3. **¿Modificaron el script?** No. Está byte a byte en `config/`. Las categorías iniciales están
   aparte, en `datos_iniciales.sql`. La única adaptación es que el `CREATE DATABASE` se ejecuta
   conectado a `postgres` y fuera de una transacción, como indica el propio script en su
   comentario.
4. **¿Cómo manejan los UUID?** PostgreSQL los genera (`DEFAULT gen_random_uuid()`) y los
   recuperamos con `INSERT … RETURNING id`. En Java son `java.util.UUID` y en el JSON viajan
   como texto.
5. **¿Por qué `BigDecimal` y no `double`?** El dinero no admite errores de redondeo:
   0.1 + 0.2 ≠ 0.3 en `double`. Las columnas son `DECIMAL(12,2)` y el JSON se lee con
   `USE_BIG_DECIMAL_FOR_FLOATS`.
6. **¿Qué pasa si el servidor se apaga con subastas abiertas?** El estado está en la base. Al
   volver, el planificador cierra en el primer segundo las que vencieron y activa las
   programadas.
7. **¿Un cliente puede hacer trampa enviando JSON a mano?** No puede actuar en nombre de otro:
   el usuario sale de la sesión del socket. Todas las reglas se validan en el servidor, y un
   JSON inválido recibe una respuesta de error sin tumbar la conexión.
8. **¿Por qué el precio de reserva no se muestra?** Así funciona eBay: si los postores lo
   conocieran, pujarían justo eso. El detalle solo dice «tiene reserva» y si «se alcanzó».
9. **¿Cómo prueban algo que depende del tiempo (cierres a los 10 minutos)?** La hora viene de
   un `Clock` inyectado. En las pruebas usamos `RelojAjustable` y lo adelantamos con
   `reloj.avanzar(Duration.ofMinutes(10))`.
10. **¿Qué es `sealed` en `MensajeProtocolo`?** Restringe las implementaciones a `Respuesta` y
    `EventoServidor`, de modo que el compilador sabe que no hay un tercer tipo de mensaje.
11. **¿Por qué un `ClienteApp` aparte de `AppClienteFX`?** Si la clase principal de un JAR
    extiende `Application`, Java exige JavaFX como módulo y falla con «JavaFX runtime
    components are missing». Un *launcher* que no la extiende lo evita.
12. **¿Cuántos clientes soporta?** El pool admite 64 conexiones simultáneas (`MAX_CLIENTES`). El
    simulador abre 4 sockets adicionales sin problema.
13. **¿Qué patrón de diseño usaron?**
    - **Proxy:** `ClienteSocketSubastas` implementa el contrato y reenvía por la red.
    - **Fachada:** `ManejadorContratoBD`.
    - **Observador / publicación-suscripción:** `BusEventos` y los oyentes del cliente.
    - **Unidad de trabajo:** `Operacion` dentro de la transacción.
    - **Inyección de dependencias:** el `Clock` y el `PublicadorEventos`.

---

## 9. Comandos útiles

```bash
# Ejecutar solo las pruebas de las subastas (con PostgreSQL)
DBCOMP_PG_HOST=localhost DBCOMP_PG_USER=postgres DBCOMP_PG_PASSWORD=tu_clave \
  ./mvnw -pl servidor-subastas test

# Arrancar sin construir los JAR (desde servidor-subastas)
../mvnw exec:java          # servidor
../mvnw javafx:run         # cliente
```

Ejemplo de mensajes en el socket (una línea cada uno):

```json
{"accion":"PUJAR","parametros":{"idSubasta":"6f1c…","monto":150.00},"idSolicitud":"a1b2…"}
{"ok":true,"mensaje":"Puja registrada: vas ganando con $150.00.","datos":[{…}],"idSolicitud":"a1b2…"}
{"tipoEvento":"NUEVA_PUJA","mensaje":"ana pujó $150.00 en «Reloj antiguo»","datos":{…}}
```
