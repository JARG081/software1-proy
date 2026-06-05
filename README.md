# Gas Corocora - Proyecto BPM / Software 1

Este repositorio implementa una arquitectura BPM para una empresa de gas domiciliario. El proyecto quedó dividido en cuatro aplicaciones principales:

| Servicio | Puerto | Rol en la arquitectura |
|---|---:|---|
| `software1.cliente` | `9001` | Software externo para clientes. Permite registrar clientes, propiedades, solicitudes, pagos y soportes. Inicia procesos BPMN desde fuera de Camunda. |
| `centralSys` | `9003` | Software externo para empleados. Permite consultar, reclamar y completar tareas humanas de Camunda. También permite responder solicitudes de negocio. |
| `transactionalSoftware` | `9002` | Software transaccional. Registra operaciones reales de negocio: órdenes técnicas, facturas, pagos y transacciones operativas. También contiene un worker externo de Camunda. |
| `gasCorocora` | `9000` | BPM Engine basado en Camunda 7. Despliega modelos BPMN/DMN/forms y expone REST API de Camunda. |

Además se usan dos bases PostgreSQL:

| Base | Uso |
|---|---|
| `bpm_engine` | Tablas internas de Camunda: procesos, tareas, variables, historial, despliegues. |
| `gas_corocora_request` | Datos de negocio de clientes, propiedades, solicitudes, contratos, facturas y transacciones operativas. |

El proyecto también queda preparado para usar almacenamiento externo compatible con S3/Cloudflare R2 para archivos de soporte.

---

## Requerimientos de implementación cubiertos

| Requerimiento | Estado | Dónde está |
|---|---|---|
| External software for clients | Implementado | `software1.cliente` |
| External software for employees | Implementado | `centralSys` |
| Transactional software | Implementado | `transactionalSoftware` |
| BPM engine | Implementado | `gasCorocora` |
| User task | Implementado | BPMN `gascorocora-implementacion.bpmn` |
| Service task | Implementado | BPMN `gascorocora-implementacion.bpmn` |
| Business Rule task | Implementado | BPMN + DMN existentes |
| Send task / Message event | Implementado | `sendTask`, `ContratoFirmado`, `PagoRecibido` |
| Receive task / Message Intermediate Catch Event | Implementado | Eventos `ContratoFirmado` y `PagoRecibido` |
| Script task | Implementado | Subproceso `visita_tecnica_callable` |
| Call Activity | Implementado | `nuevo_cliente_gas` llama a `visita_tecnica_callable` |
| Java Class implementation | Implementado | `AuditarProcesoDelegate` con `camunda:class` |
| Delegate Expression | Implementado | `registrarSolicitudDelegate`, `sendContract`, `notificarMoraDelegate`, etc. |
| Expression - cálculo aritmético básico | Implementado | `${(consumo * tarifa).longValue()}` |
| Expression - método público Java | Implementado | `${gasRules.calcularCargoConexion(costoBase, estrato)}` |
| Connector para API externa | Implementado | Conector HTTP hacia `transactionalSoftware` |
| Instancia iniciada externamente | Implementado | `software1.cliente` y `centralSys` llaman REST de Camunda |
| Actividad finalizada externamente | Implementado | `centralSys` completa tareas humanas por REST |
| External service task Worker | Implementado | `CamundaExternalTaskWorker` en `transactionalSoftware` |
| Tres procesos de negocio | Implementado | `nuevo_cliente_gas`, `facturacion_servicio_gas`, `suspension_reconexion_gas` |
| Dockerized | Implementado | `docker-compose.yml` y Dockerfile por servicio |
| External service for file storage | Implementado | `S3StorageService` en `software1.cliente` |
| Time boundary events | Implementado | Eventos temporizados en nuevo cliente y suspensión/reconexión |

---

## Procesos BPMN principales

El archivo nuevo de integración está en:

```text
 gasCorocora/src/main/resources/static.bpmn/gascorocora-implementacion.bpmn
```

### 1. `nuevo_cliente_gas`

Flujo real:

```text
Cliente radica solicitud desde software1.cliente
        ↓
software1.cliente inicia instancia BPMN en Camunda
        ↓
Camunda registra y audita solicitud
        ↓
DMN evalúa viabilidad técnica
        ↓
Empleado revisa solicitud en centralSys
        ↓
Call Activity ejecuta visita técnica
        ↓
Script task normaliza resultado técnico
        ↓
Camunda calcula cargo de conexión usando método Java público
        ↓
Connector HTTP crea orden en transactionalSoftware
        ↓
Camunda envía contrato
        ↓
Cliente firma contrato mediante mensaje externo `ContratoFirmado`
        ↓
Proceso finaliza como cliente conectado
```

Elementos importantes usados en este proceso:

- User task: revisar solicitud.
- Service task: registrar solicitud, auditar, calcular cargo.
- Business Rule task: evaluar viabilidad.
- Call Activity: visita técnica.
- Script task: dentro del subproceso de visita técnica.
- Connector HTTP: creación de orden en transaccional.
- Message Catch Event: espera `ContratoFirmado`.
- Time boundary event: recordatorio si la revisión se demora.

### 2. `facturacion_servicio_gas`

Flujo real:

```text
Empleado o sistema inicia ciclo de facturación
        ↓
Se registra lectura manual
        ↓
DMN valida lectura de consumo
        ↓
Expression calcula valor base: consumo * tarifa
        ↓
External service task queda en topic `generar-factura-topic`
        ↓
transactionalSoftware toma la tarea como worker externo
        ↓
transactionalSoftware genera factura y completa la tarea en Camunda
        ↓
Empleado aprueba facturación
        ↓
Camunda notifica factura
```

### 3. `suspension_reconexion_gas`

Flujo real:

```text
Se detecta mora
        ↓
Camunda registra mora
        ↓
DMN clasifica suspensión
        ↓
Send task notifica mora al cliente
        ↓
Empleado confirma suspensión
        ↓
El proceso espera mensaje externo `PagoRecibido`
        ↓
Cliente paga desde software1.cliente
        ↓
software1.cliente registra pago en transactionalSoftware
        ↓
software1.cliente correlaciona mensaje `PagoRecibido` en Camunda
        ↓
Empleado confirma reconexión
        ↓
Proceso finaliza
```

---

## Cómo ejecutar con Docker

Desde la raíz del proyecto:

```bash
docker compose up --build
```

Servicios disponibles:

```text
Camunda Webapp:           http://localhost:9000
Camunda REST API:         http://localhost:9000/engine-rest
Software clientes:        http://localhost:9001
Software transaccional:   http://localhost:9002
Software empleados:       http://localhost:9003
PostgreSQL Camunda:       localhost:5452
PostgreSQL negocio:       localhost:5433
```

Nota: `transactionalSoftware` se mantiene como API REST backend. `centralSys` ahora incluye una interfaz web estática completa, similar a la de `software1.cliente`, para empleados. Desde `http://localhost:9003` puedes consultar tareas BPM, reclamar y completar user tasks, revisar solicitudes de clientes, iniciar procesos y correlacionar mensajes BPMN. También puedes verificar el estado de los servicios con:

```text
http://localhost:9002/health
http://localhost:9002/api/transactional/health
http://localhost:9003/health
http://localhost:9003/api/employee/tasks
```

Interfaz de empleados:

```text
http://localhost:9003/index.html
http://localhost:9003/tareas.html
http://localhost:9003/solicitudes.html
http://localhost:9003/procesos.html
http://localhost:9003/mensajes.html
```

Credenciales de Camunda:

```text
usuario: demo
clave:   demo
```

---

## Endpoints principales

### Software cliente `software1.cliente`

Registrar cliente:

```http
POST http://localhost:9001/api/auth/register
```

Crear propiedad:

```http
POST http://localhost:9001/api/propiedades
```

Iniciar solicitud de nuevo cliente de gas desde fuera de Camunda:

```http
POST http://localhost:9001/api/procesos/solicitar
Content-Type: application/json

{
  "propiedadId": 1,
  "idContrato": 1
}
```

Crear solicitud general e iniciar el proceso correspondiente:

```http
POST http://localhost:9001/api/solicitudes
Content-Type: application/json

{
  "tipoSolicitud": "solicitud de reconexión",
  "idCliente": 1,
  "idContrato": 1,
  "descripcion": "Cliente solicita reconexión después de pagar"
}
```

Subir archivo a S3/R2:

```http
POST http://localhost:9001/api/archivos
Content-Type: multipart/form-data
```

Registrar pago y correlacionar mensaje `PagoRecibido`:

```http
POST http://localhost:9001/api/pagos
Content-Type: application/json

{
  "processInstanceId": "ID_DE_INSTANCIA_CAMUNDA",
  "idContrato": 1,
  "valorPagado": 120000,
  "referenciaPago": "PAGO-001",
  "medioPago": "PSE"
}
```

Enviar mensaje de contrato firmado:

```http
POST http://localhost:9001/api/procesos/{processInstanceId}/contrato-firmado
```

### Software empleados `centralSys`

Interfaz web:

```text
GET http://localhost:9003
GET http://localhost:9003/tareas.html
GET http://localhost:9003/solicitudes.html
GET http://localhost:9003/procesos.html
GET http://localhost:9003/mensajes.html
```

La interfaz usa los mismos endpoints REST que se documentan abajo. Desde el navegador permite:

- consultar tareas humanas activas de Camunda;
- reclamar tareas con un usuario funcionario;
- completar actividades humanas externamente enviando variables JSON;
- revisar y responder solicitudes de negocio;
- iniciar los tres procesos BPMN implementados;
- correlacionar mensajes como `PagoRecibido` y `ContratoFirmado`.

Listar tareas humanas activas:

```http
GET http://localhost:9003/api/employee/tasks
```
Listar tareas por grupo candidato:

```http
GET http://localhost:9003/api/employee/tasks?candidateGroup=empleados
```

Reclamar tarea:

```http
POST http://localhost:9003/api/employee/tasks/{taskId}/claim
Content-Type: application/json

{
  "userId": "analista1"
}
```

Completar tarea humana desde fuera de Camunda:

```http
POST http://localhost:9003/api/employee/tasks/{taskId}/complete
Content-Type: application/json

{
  "aprobado": true,
  "observaciones": "Validado por empleado"
}
```

Listar instancias activas:

```http
GET http://localhost:9003/api/employee/processes
```

Iniciar proceso desde software de empleados:

```http
POST http://localhost:9003/api/employee/processes/facturacion_servicio_gas/start
Content-Type: application/json

{
  "idContrato": 1,
  "consumo": 130,
  "tarifa": 2100
}
```

Correlacionar mensajes:

```http
POST http://localhost:9003/api/employee/messages/PagoRecibido?processInstanceId=ID_INSTANCIA
```

### Software transaccional `transactionalSoftware`

Estado del servicio:

```http
GET http://localhost:9002/api/transactional/health
```

Crear orden técnica:

```http
POST http://localhost:9002/api/transactional/ordenes/crear
```

Generar factura:

```http
POST http://localhost:9002/api/transactional/facturas/generar
```

Confirmar pago:

```http
POST http://localhost:9002/api/transactional/pagos/confirmar
```

Consultar transacciones de un proceso:

```http
GET http://localhost:9002/api/transactional/procesos/{processInstanceId}/transacciones
```

---

## Configuración de almacenamiento externo S3/R2

El servicio `software1.cliente` usa `S3StorageService`.

Variables de entorno:

```bash
AWS_ACCESS_KEY_ID=...
AWS_SECRET_ACCESS_KEY=...
AWS_REGION=auto
AWS_S3_ENDPOINT=https://xxxx.r2.cloudflarestorage.com
AWS_BUCKET=msgf-documents
```

No se recomienda dejar credenciales reales escritas en `application.properties`.

---

## Notas de implementación

- `software1.cliente` no solo guarda solicitudes en la base de negocio; ahora también inicia instancias BPMN por REST.
- `centralSys` representa el cierre externo de actividades humanas: consulta tareas y las completa mediante REST API de Camunda.
- `transactionalSoftware` representa la capa transaccional real: guarda órdenes, facturas y pagos en la base de negocio.
- El worker externo de `transactionalSoftware` consulta periódicamente Camunda con `fetchAndLock` sobre el topic `generar-factura-topic`.
- `gasCorocora` contiene implementaciones por Java Class, Delegate Expression, Expression, Connector, Script y Call Activity.
- El modelo nuevo no elimina los BPMN anteriores; los deja como referencia y agrega un BPMN más claro para cumplir los requisitos de implementación.

---

## Recomendaciones para entrega

Antes de subir a GitHub:

```bash
# construir todo con Docker
docker compose build

# levantar servicios
docker compose up
```

También es recomendable no subir carpetas generadas como:

```text
target/
build/
.gradle/
.idea/
```

El `.gitignore` ya debería cubrir la mayoría de estos casos.


## CentralSys: interfaz por roles

`centralSys` es el software externo para empleados y ahora incluye una interfaz pensada para trabajadores, no para consumo manual de endpoints. La raíz del servicio abre el portal en `http://localhost:9003`.

### Usuarios demo

| Rol | Usuario | Contraseña | Qué puede hacer |
|---|---|---|---|
| Técnico / personal de campo | `tecnico` | `tecnico123` | Ver y completar tareas técnicas como visitas de campo y reconexiones. |
| Operador | `operador` | `operador123` | Revisar solicitudes, responder radicados, iniciar proceso de nuevo cliente y confirmar contratos firmados. |
| Encargado financiero | `financiero` | `financiero123` | Gestionar tareas de facturación/cartera, iniciar facturación o suspensión/reconexión y confirmar pagos recibidos. |

### Pantallas principales

- `auth.html`: inicio de sesión por rol.
- `dashboard.html`: tablero con acciones permitidas según el rol.
- `tareas.html`: bandeja de tareas BPMN filtrada por grupos candidato de Camunda.
- `solicitudes.html`: tabla de solicitudes creadas desde `software1.cliente`; operador y financiero pueden responderlas mediante formulario.
- `procesos.html`: formularios para iniciar procesos BPMN permitidos por rol.
- `mensajes.html`: formularios para correlacionar eventos externos como `ContratoFirmado` o `PagoRecibido`.

### Mapeo de roles con Camunda

| Rol CentralSys | Grupos Camunda consultados |
|---|---|
| Técnico | `tecnicos` |
| Operador | `empleados`, `analistas`, `supervisores` |
| Encargado financiero | `facturacion`, `cartera` |

El frontend no pide escribir JSON ni conocer endpoints: al atender una tarea, muestra un formulario diferente para técnico, operador o financiero y luego envía las variables necesarias a Camunda usando la API interna de `centralSys`. Las acciones sensibles también envían cabeceras `X-Employee-Role` / `X-Employee-User` y el backend valida que el rol pueda iniciar ese proceso, responder solicitudes o correlacionar ese mensaje BPMN.

---

## Revisión de coherencia BPMN ↔ aplicaciones

Esta versión deja explícito el flujo real entre las aplicaciones y Camunda:

| Proceso BPMN canónico | Quién lo inicia | Quién lo atiende desde CentralSys | Eventos externos | Datos principales |
|---|---|---|---|---|
| `nuevo_cliente_gas` | Cliente desde `software1.cliente` o operador desde `centralSys` | Operador revisa solicitud, técnico hace visita, operador/supervisor aprueba reporte | `ContratoFirmado` | `clienteId`, `solicitudId`, `direccion`, `distanciaRed`, `condicionesSeguridad`, `costoBase`, `estrato`, `cargoConexion` |
| `facturacion_servicio_gas` | Encargado financiero desde `centralSys` o solicitud tipo factura/lectura desde cliente | Operador registra lectura, financiero aprueba facturación | Worker externo `generar-factura-topic` | `idContrato`, `consumo`, `tarifa`, `valorBaseFactura`, `facturaId`, `valorFactura` |
| `suspension_reconexion_gas` | Encargado financiero desde `centralSys` o solicitud de mora/suspensión/reconexión desde cliente | Financiero confirma suspensión, cliente paga, técnico confirma reconexión | `PagoRecibido` | `idContrato`, `diasMora`, `montoDeuda`, `suspensionConfirmada`, `pagoRecibido`, `reconexionConfirmada` |
| `visita_tecnica_callable` | No se inicia desde interfaz; lo llama `nuevo_cliente_gas` con Call Activity | Técnico y operador/supervisor | No aplica | `resultadoTecnico`, `presion`, `caudal`, `temperatura`, `reporteTecnicoAprobado` |

### BPMN adicionales del repositorio

Los archivos `NuevoCliente.bpmn`, `FacturarServicioGas.bpmn` y `SuspensionServicioGas.bpmn` son modelos anteriores del dominio. Se conservan como referencia del modelado original, pero las aplicaciones actuales usan los tres process keys canónicos anteriores porque son los que tienen endpoints, formularios, roles y variables alineadas.

Los modelos de monitoreo/fallas (`monitorearRedDistribucion.bpmn`, `gestionarReportesFallas.bpmn` y `realizarVisitaTecnica.bpmn`) siguen siendo modelos auxiliares. No forman parte del flujo principal cliente/empleado/transaccional, salvo que se quieran activar como una línea adicional de mantenimiento de red.

### Corrección aplicada al error HTTP 500 al completar tareas

El error que aparecía en CentralSys al completar una tarea humana podía ocurrir porque, justo después de completar la tarea, Camunda ejecutaba actividades automáticas posteriores. Si una actividad posterior fallaba por variables incompletas, conector HTTP o worker, el navegador solo mostraba `Error HTTP 500`.

Para corregirlo se aplicaron estos cambios:

1. `centralSys` ahora arma variables diferentes según la tarea BPMN real (`taskDefinitionKey`). Ya no envía el mismo formulario genérico para cualquier tarea.
2. El backend de `centralSys` normaliza variables mínimas esperadas por los DMN y service tasks: `consumo`, `tarifa`, `costoBase`, `estrato`, `diasMora`, `montoDeuda`, etc.
3. Las user tasks críticas tienen continuación asíncrona (`camunda:asyncAfter="true"`) para que el usuario no reciba un 500 si falla una actividad automática posterior; el error quedaría como incidente de Camunda para revisión técnica.
4. `centralSys` ahora devuelve mensajes JSON claros cuando Camunda rechaza una operación, en lugar de mostrar solo `Error HTTP 500`.
5. Cuando se completa una tarea BPMN, `centralSys` intenta sincronizar el estado visible en la tabla `solicitud` para que el software de cliente y el de empleados muestren un estado coherente.
6. El cliente ahora puede confirmar el mensaje `ContratoFirmado` desde su pantalla de procesos y el pago intenta correlacionar `PagoRecibido` cuando encuentra una solicitud de suspensión/reconexión activa para el contrato.

## Ajuste final: BPMN realmente usados por las aplicaciones

En esta versión se corrigió la integración para que las aplicaciones no dependan de un único BPMN consolidado. Ahora los procesos de negocio principales se ejecutan desde sus archivos BPMN originales:

| Archivo BPMN | Process key usado por las aplicaciones | Quién lo inicia | Quién atiende tareas |
|---|---|---|---|
| `NuevoCliente.bpmn` | `nuevo_cliente_gas` | `software1.cliente` y `centralSys` operador | Operador, supervisores y técnicos |
| `FacturarServicioGas.bpmn` | `facturacion_servicio_gas` | `centralSys` financiero | Lectores, facturación y cartera |
| `SuspensionServicioGas.bpmn` | `suspension_reconexion_gas` | `centralSys` financiero y solicitudes del cliente | Cartera y técnicos |
| `realizarVisitaTecnica.bpmn` | `realizar_visita_tecnica` | Llamado desde `NuevoCliente.bpmn` mediante Call Activity | Operador, técnico, supervisor y cartera |

El archivo `gascorocora-implementacion.bpmn` ya no duplica los tres procesos principales. Fue refactorizado como un orquestador técnico (`orquestador_gascorocora`) que demuestra cómo llamar a los otros BPMN mediante Call Activity y cómo usar un conector HTTP contra el software transaccional.

### Alineación por rol en CentralSys

- **Operador**: puede iniciar `nuevo_cliente_gas` y atender tareas de grupos `empleados`, `lectores` y `supervisores`.
- **Técnico**: atiende tareas de campo del grupo `tecnicos`, incluyendo validación, diagnóstico, suspensión física y reconexión.
- **Encargado financiero**: inicia `facturacion_servicio_gas` y `suspension_reconexion_gas`, y atiende tareas de grupos `facturacion` y `cartera`.

### Mensajes externos usados por cliente y empleados

- `ContratoFirmado`: usado por `NuevoCliente.bpmn` para continuar después de enviar el contrato.
- `PagoRecibido`: usado por `SuspensionServicioGas.bpmn` cuando el cliente paga antes de la suspensión.
- `PagoConfirmado`: usado por `SuspensionServicioGas.bpmn` cuando el pago se confirma después de una suspensión y se debe reconectar.

### Requisitos de implementación cubiertos

- **User task**: presentes en los tres procesos principales.
- **Service task**: presentes en los tres procesos principales.
- **Business Rule task**: usa DMN en `NuevoCliente.bpmn`, `FacturarServicioGas.bpmn` y `SuspensionServicioGas.bpmn`.
- **Send task**: usado en `NuevoCliente.bpmn` para notificaciones y contrato.
- **Receive task / message event**: `ContratoFirmado`, `PagoRecibido` y `PagoConfirmado`.
- **Script task**: presente en `gascorocora-implementacion.bpmn`.
- **Call Activity**: `NuevoCliente.bpmn` llama `realizar_visita_tecnica`; el orquestador llama los tres BPMN principales.
- **Java Class**: usado por tareas de monitoreo y auditoría.
- **Delegate Expression**: usado por tareas como `${assignInspection}`, `${sendContract}`, `${registrarMoraDelegate}`.
- **Expression aritmética**: usada en `FacturarServicioGas.bpmn` para calcular la factura.
- **Expression con método público Java**: disponible mediante `GasRules`.
- **Connector HTTP**: `gascorocora-implementacion.bpmn` verifica el API del `transactionalSoftware`.
- **External worker**: `transactionalSoftware` escucha el topic `generar-factura-topic`.
- **Instancia iniciada externamente**: `software1.cliente` y `centralSys` inician procesos por REST.
- **Actividad terminada externamente**: `centralSys` completa tareas humanas por REST.
- **Time events**: `SuspensionServicioGas.bpmn` usa eventos de tiempo para vencimiento y plazo.

## Ajuste de coherencia final: inspección de instalación y pantallas de usuario

Esta versión separa la visita técnica de mantenimiento/fallas de la inspección que se requiere para conectar un nuevo cliente.

### BPMN usados por la aplicación

| Archivo BPMN | Process key | Uso real |
|---|---|---|
| `NuevoCliente.bpmn` | `nuevo_cliente_gas` | Solicitud de conexión de un nuevo cliente. |
| `InspeccionInstalacionCliente.bpmn` | `inspeccion_instalacion_cliente` | Subproceso llamado desde `NuevoCliente.bpmn` mediante Call Activity para agendar, ejecutar y aprobar la inspección de instalación. |
| `FacturarServicioGas.bpmn` | `facturacion_servicio_gas` | Lectura, cálculo, validación y envío de factura. |
| `SuspensionServicioGas.bpmn` | `suspension_reconexion_gas` | Mora, suspensión, pago y reconexión. |
| `realizarVisitaTecnica.bpmn` | `realizar_visita_tecnica` | Visita técnica de mantenimiento/fallas. Ya no es llamado por `NuevoCliente.bpmn`. |

### Cambio importante en `NuevoCliente.bpmn`

La Call Activity del flujo de nuevo cliente ahora llama a:

```text
inspeccion_instalacion_cliente
```

y no a:

```text
realizar_visita_tecnica
```

Esto evita mezclar la visita de mantenimiento/fallas con la inspección necesaria para una nueva conexión.

### CentralSys sin lenguaje técnico para empleados

El frontend de CentralSys fue ajustado para que los trabajadores vean formularios, bandejas y códigos de seguimiento, no conceptos internos del motor. Se reemplazaron textos visibles como BPMN, Camunda, instancia y mensajes técnicos por términos de negocio como tareas, gestiones, confirmaciones y seguimiento.

Además, la bandeja por rol ahora tiene un respaldo adicional: si una tarea quedó creada con grupo candidato diferente, con asignación directa o sin grupo candidato claro, el backend consulta las tareas activas y las filtra por rol usando nombre y clave de tarea. Esto corrige el caso en el que el motor mostraba tareas pendientes para operador pero CentralSys no las listaba.

### Mapeo de tareas por rol

| Rol | Qué ve en CentralSys |
|---|---|
| Técnico | Inspección de inmueble, reportes de campo, validaciones técnicas, suspensión física y reconexión. |
| Operador | Revisión de solicitudes, agendamiento de inspección, aprobación operativa y lecturas. |
| Encargado financiero | Facturación, cartera, mora, confirmaciones de pago y suspensión/reconexión administrativa. |
