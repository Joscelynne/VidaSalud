# Documentación Técnica Integral — VidaSalud

Documentación técnica de referencia del proyecto **VidaSalud**, basada exclusivamente en el código fuente del repositorio y la infraestructura desplegada y verificada en **AWS (`us-east-1`)**.

---

## 1. Arquitectura General y Flujo de Negocio

VidaSalud implementa una arquitectura **Cloud Native** orientada a eventos para la gestión clínica de atenciones médicas, notificaciones, auditoría y telemetría operacional:

1. **Capa de Identidad (IDaaS):** **Microsoft Entra ID** autentica usuarios vía **OAuth 2.0 / OpenID Connect (Authorization Code + PKCE)** desde React (`@azure/msal-react`), emitiendo Access Tokens JWT v2.0 con App Roles (`Admin`, `Recepcionista`, `Paciente`, `Auditor`).
2. **Capa de Entrada HTTPS y Enrutamiento:** **AWS API Gateway HTTP API (`1pn76wesfd`)** expone el dominio público HTTPS único (`https://1pn76wesfd.execute-api.us-east-1.amazonaws.com`), aplica validación JWT en rutas `/api/{proxy+}` mediante `entra_jwt` Authorizer y enruta hacia **AWS ALB (`vidasalud-alb`)**, que distribuye el tráfico según path hacia Frontend, BFF, RabbitMQ Proxy y Kafka UI.
3. **Capa de Aplicación (SPA + BFF):**
   - **Frontend (`frontend/`):** SPA React 19 + TypeScript servida por Nginx Alpine en subred privada.
   - **Backend (`ms-vidasalud-bff/`):** BFF modular en Spring Boot 3.4.3 / Java 21 (OAuth2 Resource Server Stateless) que valida permisos finos (`@PreAuthorize` + control de propiedad IDOR), ejecuta consultas `JdbcTemplate` sobre RDS y publica eventos hacia RabbitMQ y Kafka.
4. **Capa de Datos:** **AWS RDS PostgreSQL 16.13** en subredes aisladas (`database_subnets`), versionada con **Flyway (`V1` a `V4`)**.
5. **Capa de Mensajería y Streaming (`vidasalud-messaging`):**
   - **RabbitMQ 3.13.7 (Clúster 2 nodos):** enrutamiento transaccional de comandos/eventos clínicos y notificaciones mediante exchanges `direct` y `topic`, ACK/NACK manual y Dead Letter Queues (`dlx` + `dlq`) con registro persistente.
   - **Apache Kafka (3 ZooKeeper + 3 Brokers) + Kafka UI:** streaming distribuido con replicación `RF=3`, `min.insync.replicas=2`, retención diferenciada, 2 consumer groups y telemetría HTTP en tiempo real.

### Diagrama de Secuencia — Flujo Conductor (Agendamiento y Confirmación de Cita)

```mermaid
sequenceDiagram
    actor U as "Usuario (Paciente / Staff)"
    participant Entra as "Microsoft Entra ID"
    participant FE as "React SPA + Axios"
    participant APIGW as "AWS API Gateway (JWT Authorizer)"
    participant BFF as "Spring Boot BFF"
    participant RDS as "AWS RDS PostgreSQL"
    participant RMQ as "RabbitMQ Cluster (2 Nodos)"
    participant KFK as "Kafka Cluster (3 Brokers)"

    U->>Entra: Login OIDC PKCE
    Entra-->>FE: Access Token JWT (v2.0 + roles)
    FE->>APIGW: POST /api/appointments + Bearer JWT
    APIGW->>APIGW: Valida firma, issuer y audience JWT
    APIGW->>BFF: Forward via ALB hacia /api/appointments
    BFF->>RDS: INSERT INTO vidasalud_appointments (patient_sub, status='PENDING')
    BFF->>RMQ: Publish AppointmentCreatedEvent (vidasalud.direct.exchange / citas.crear)
    BFF->>RMQ: Publish NotificationAuditEvent (vidasalud.topic.exchange / vidasalud.notificacion.cita.creada)
    BFF->>KFK: Send AtencionMetricaEvent (vidasalud.atenciones.stream, key=specialty)
    BFF-->>FE: HTTP 201 Created
    RMQ-->>BFF: NotificationAuditConsumer recibe y persiste en vidasalud_notifications (basicAck)
    APIGW->>BFF: RequestLoggingFilter emite TelemetriaClinicaEvent a vidasalud.telemetria.stream
    KFK-->>BFF: AtencionMetricaConsumer y TelemetriaClinicaConsumer procesan eventos
```

---

## 2. Infraestructura AWS y Terraform (`terraform/`)

Toda la infraestructura en la región `us-east-1` se define en [terraform/main.tf](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/terraform/main.tf), [terraform/variables.tf](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/terraform/variables.tf) y [terraform/outputs.tf](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/terraform/outputs.tf):

### 2.1 Red y Segmentación
- **VPC:** `vidasalud-vpc` (`10.0.0.0/16`) con DNS habilitado.
- **Subredes Públicas (2 AZs):** `10.0.1.0/24`, `10.0.2.0/24` (ALB + 2 NAT Gateways + Internet Gateway).
- **Subredes Privadas (2 AZs):** `10.0.11.0/24`, `10.0.12.0/24` (instancias EC2 `messaging`, `bff`, `frontend`; sin IPs públicas ni puerto 22 abierto).
- **Subredes Database (2 AZs):** `10.0.21.0/24`, `10.0.22.0/24` (RDS PostgreSQL accesible solo desde el Security Group del BFF en puerto `5432`).

### 2.2 API Gateway (`1pn76wesfd`) y ALB (`vidasalud-alb`)
- **JWT Authorizer (`vidasalud-entra-jwt-authorizer`):**
  - `authorizer_type`: `JWT`
  - `identity_sources`: `["$request.header.Authorization"]`
  - `issuer`: `https://login.microsoftonline.com/877a72d5-ba5e-45e0-8b5c-ebb0268f993a/v2.0`
  - `audience`: `["693636ac-8558-4324-851a-974c8dce1005", "api://693636ac-8558-4324-851a-974c8dce1005"]`
- **Rutas API Gateway:**
  - `GET`, `POST`, `PUT`, `PATCH`, `DELETE /api/{proxy+}` → protegidas con `authorization_type = "JWT"` hacia integración `api_proxy` (`overwrite:path = "/api/$request.path.proxy"`).
  - `OPTIONS /api/{proxy+}` → sin authorizer (`api_proxy`) para preflight CORS.
  - `ANY /` y `ANY /{proxy+}` → sin authorizer para servir SPA React, `/actuator/health`, `/rabbitmq/*` y `/kafka-ui/*`.
- **Reglas del ALB (HTTP `:80`):**
  - Prioridad `10`: `/api/*`, `/actuator/*` → Target Group `bff` (`:8080`).
  - Prioridad `20`: `/kafka-ui`, `/kafka-ui/*` → Target Group `kafka_ui` (`:8090`).
  - Prioridad `30`: `/rabbitmq`, `/rabbitmq/*` → Target Group `rabbitmq_ui` (`:15672`).
  - Default: Target Group `frontend` (`:80`).

### 2.3 Cómputo, Almacenamiento y Observabilidad
- **EC2 `vidasalud-messaging` (`t3.medium`, `10.0.11.176`):** corre el stack de [docker-compose.messaging.yml](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/docker-compose.messaging.yml) (10 contenedores con `mem_limit` y rotación `json-file` `10m x 3`) + `1 GB` swap.
- **EC2 `vidasalud-bff` (`t3.small`, `10.0.11.253`):** corre imagen `vidasalud/bff:v3` (`--memory 1024m`, `SPRING_PROFILES_ACTIVE=prod`, `SPRING_SQL_INIT_MODE=never`, `awslogs` hacia `/aws/vidasalud/bff`) + `1 GB` swap.
- **EC2 `vidasalud-frontend` (`t3.micro`, `10.0.12.250`):** corre imagen `vidasalud/frontend:v4` (`--memory 256m`, `awslogs` hacia `/aws/vidasalud/frontend`) + `1 GB` swap.
- **RDS PostgreSQL (`vidasalud-db`):** `db.t3.micro`, PostgreSQL `16.13`, privada (`publicly_accessible = false`).
- **ECR:** repositorios `vidasalud/bff` y `vidasalud/frontend` con `image_tag_mutability = "IMMUTABLE"`, escaneo al push y lifecycle policies (expiración de untagged a 1 día y retención de 10 imágenes taggeadas).
- **CloudWatch:** Log Groups `/aws/vidasalud/frontend`, `/aws/vidasalud/bff`, `/aws/vidasalud/messaging` (retención 7 días en `dev.tfvars`) y 4 alarmas (`bff-unhealthy-targets`, `frontend-unhealthy-targets`, `rds-high-cpu`, `bff-high-cpu`).
- **Secrets Manager:** secretos `vidasalud/rds/prod` y `vidasalud/messaging/prod`.

---

## 3. Seguridad, Autenticación y Autorización (RBAC)

### 3.1 Frontend (MSAL / Entra ID)
- Archivo [frontend/src/auth/authConfig.ts](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/frontend/src/auth/authConfig.ts): configura `clientId`, `authority` del tenant, `redirectUri = window.location.origin` y `cacheLocation: 'sessionStorage'`.
- [AuthContext.tsx](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/frontend/src/contexts/AuthContext.tsx) y [jwt.ts](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/frontend/src/utils/jwt.ts): decodifican el Access Token sin asignar roles falsos por defecto (`[]` si no existen claims `roles`), implementan `acquireTokenSilent` con fallback interactivo ante `InteractionRequiredAuthError` y pasan `account` al ejecutar `logoutRedirect`.
- [api.ts](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/frontend/src/services/api.ts): interceptor de petición inyecta `Authorization: Bearer <token>`; ante `401` intenta una renovación forzada (`forceRefresh: true`) antes de propagar el error.
- [RoleGuard.tsx](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/frontend/src/guards/RoleGuard.tsx): espera `isLoading` antes de evaluar roles y redirigir a `/unauthorized`.

### 3.2 Backend (`ms-vidasalud-bff`)
- [SecurityConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/SecurityConfig.java): política `STATELESS`, CSRF deshabilitado, respuestas JSON personalizadas (`401` vía `CustomAuthenticationEntryPoint` y `403` vía `CustomAccessDeniedHandler`), validación JWT OAuth2 Resource Server y captura de identidad verificada (`VERIFIED_USER_ATTR`) después de `BearerTokenAuthenticationFilter`.
- [JwtAuthenticationConverterConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/JwtAuthenticationConverterConfig.java): convierte scopes (`SCOPE_*`) y normaliza roles (`Admin`, `Recepcionista`, `Paciente`, `Auditor`) a `ROLE_<Rol>`.
- [CorsConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/CorsConfig.java): orígenes explícitos mediante `vidasalud.cors.allowed-origins` (`https://1pn76wesfd.execute-api.us-east-1.amazonaws.com` y `http://localhost:5173`).
- [RequestLoggingFilter.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/filter/RequestLoggingFilter.java): `@Order(Ordered.HIGHEST_PRECEDENCE)` inyecta `X-Trace-Id`, registra `[BFF AUDIT LOG]`, persiste eventos relevantes en `vidasalud_audit_logs` y publica telemetría en Kafka para `/api/**`.
- [application-prod.yml](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/resources/application-prod.yml) y [application.yml](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/resources/application.yml): desactivan `spring.sql.init.mode`, reducen verbosidad de logs en producción y ocultan detalles internos de `/actuator/health` (`show-details: when-authorized`).

---

## 4. Base de Datos y Migraciones Flyway (`V1` a `V4`)

Las migraciones residen en `ms-vidasalud-bff/src/main/resources/db/migration/`:
1. **`V1__create_appointment_table.sql`:** tabla `vidasalud_appointments` con constraint `CHECK (status IN ('PENDING', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'))`.
2. **`V2__migrate_existing_appointments.sql`:** normaliza registros históricos previos si existen.
3. **`V3__create_notifications_table.sql`:** tabla `vidasalud_notifications` con índice descendente por `created_at`.
4. **`V4__ownership_dlq_and_catalog.sql`:**
   - Añade columna indexada `patient_sub` a `vidasalud_appointments` y `vidasalud_notifications` para aislamiento estricto por dueño (prevención de IDOR).
   - Crea `vidasalud_dlq_events` para auditar mensajes rechazados hacia colas Dead Letter.
   - Crea `vidasalud_audit_logs` para persistir trazas reales de auditoría y accesos denegados.
   - Crea `vidasalud_specialties` y siembra de forma idempotente 10 especialidades (`SPEC-01` a `SPEC-10`).

---

## 5. Catálogo de Endpoints del BFF (`/api/**`)

| Controlador | Método y Ruta | Roles (`SecurityConfig` / `@PreAuthorize`) | Descripción |
|---|---|---|---|
| `UserController` | `GET /api/me` | Cualquier JWT autenticado | Retorna claims verificados (`oid`, `name`, `email`, `roles`, `scopes`). |
| `AppointmentController` | `GET /api/appointments` | `Admin`, `Recepcionista`, `Paciente` | Lista todas las citas (`Admin`/`Recepcionista`) o solo las propias por `patient_sub` (`Paciente`). |
| `AppointmentController` | `GET /api/appointments/{id}` | `Admin`, `Recepcionista`, `Paciente` | Obtiene detalle de cita validando propiedad (`403` si otro `Paciente`). |
| `AppointmentController` | `POST /api/appointments` | `Admin`, `Recepcionista`, `Paciente` | Persiste cita en RDS (fuerza `PENDING` e ID generado para `Paciente`), publica en RabbitMQ (`direct` + `topic`) y Kafka (`atenciones.stream`). |
| `AppointmentController` | `POST /api/appointments/{id}/confirm` | `Admin`, `Recepcionista` | Confirma de forma idempotente (`WHERE id=? AND status='PENDING'`) y emite eventos RabbitMQ + Kafka. |
| `NotificationController` | `GET /api/notifications` | `Admin`, `Recepcionista`, `Paciente`, `Auditor` | Lista notificaciones paginadas (`limit`, `offset`); filtra por `patient_sub` para `Paciente`. |
| `NotificationController` | `POST /api/notifications/{id}/read` | `Admin`, `Recepcionista`, `Paciente`, `Auditor` | Marca notificación como leída verificando titular si es `Paciente`. |
| `NotificationController` | `POST /api/notifications/mark-all-read` | `Admin`, `Recepcionista`, `Paciente`, `Auditor` | Marca todas como leídas (acotado al usuario si es `Paciente`). |
| `CatalogController` | `GET /api/catalog/specialties` | `Admin`, `Recepcionista` *(HTTP filter; controlador incluye `Paciente`)* | Lista especialidades desde `vidasalud_specialties`. |
| `CatalogController` | `POST /api/catalog/specialties` | `Admin` | Registra una nueva especialidad en RDS. |
| `ReportController` | `GET /api/report/kpis` | `Admin` | KPIs reales calculados desde `vidasalud_appointments` + `vidasalud_specialties`. |
| `ReportController` | `GET /api/report/specialties` | `Admin` *(HTTP filter; controlador incluye `Auditor`)* | Desglose de citas y porcentaje por especialidad desde RDS. |
| `ReportController` | `GET /api/report/streaming-metrics` | `Admin` *(HTTP filter; controlador incluye `Auditor`)* | Contadores en vivo de consumidores Kafka. |
| `AuditController` | `GET /api/audit/logs` | `Admin`, `Auditor` | Consulta registros de `vidasalud_audit_logs`. |
| `RabbitAdminController` | `POST/GET/DELETE /api/admin/amqp/queues...`, `.../purge` | `Admin` | Crea, consulta estadísticas, purga y elimina colas no protegidas. |
| `RabbitAdminController` | `POST/DELETE /api/admin/amqp/exchanges...` | `Admin` | Declara y elimina exchanges (`404` si no existe; protege esenciales). |
| `RabbitAdminController` | `POST/DELETE /api/admin/amqp/bindings` | `Admin` | Declara y elimina bindings soportando `#`, `*` y `fanout` vacío. |
| `RabbitAdminController` | `POST /api/admin/amqp/test-publish` | `Admin` | Publica mensajes JSON de prueba hacia exchanges AMQP. |
| `RabbitAdminController` | `GET /api/admin/amqp/dlq-events` | `Admin` *(HTTP filter; controlador incluye `Auditor`)* | Lista mensajes rechazados a DLQ registrados en `vidasalud_dlq_events`. |
| `KafkaAdminController` | `GET /api/admin/kafka/topics`, `/{topicName}` | `Admin` | Lista tópicos e inspecciona particiones, líderes, réplicas e ISR. |
| `KafkaAdminController` | `POST/PATCH/DELETE /api/admin/kafka/topics...` | `Admin` | Crea tópicos, altera configuración (`retention.ms`) y elimina tópicos no protegidos. |
| `KafkaAdminController` | `GET /api/admin/kafka/consumer-groups` | `Admin` | Lista grupos, miembros, asignaciones por partición, offsets y lag. |
| `KafkaAdminController` | `POST /api/admin/kafka/consumer-groups/{groupId}/pause` & `/resume` | `Admin` | Detiene/reanuda listeners `@KafkaListener` vía `KafkaListenerEndpointRegistry`. |
| `KafkaAdminController` | `POST /api/admin/kafka/consumer-groups/{groupId}/offsets/reset` | `Admin` | Reinicia offsets (`EARLIEST` o `LATEST`) en grupos detenidos (`EMPTY`/`DEAD`). |
| `KafkaAdminController` | `POST /api/admin/kafka/publish/test` | `Admin` | Simula eventos hacia `atenciones.stream` o `telemetria.stream` con `partitionKey`. |

---

## 6. Clúster RabbitMQ (2 Nodos), DLQ y Proxy HTTPS

Definido en [docker-compose.messaging.yml](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/docker-compose.messaging.yml) y `docker/rabbitmq/`:

- **Clúster de 2 Nodos:** `vidasalud-rabbitmq-node1` (`rabbit@rabbitmq1`) y `vidasalud-rabbitmq-node2` (`rabbit@rabbitmq2`) mediante descubrimiento clásico en [docker/rabbitmq/rabbitmq.conf](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/docker/rabbitmq/rabbitmq.conf), compartiendo cookie Erlang y red `vidasalud-net`, con `management.path_prefix = /rabbitmq`.
- **Proxy HTTPS `%2F` ([docker/rabbitmq/rabbitmq-proxy.conf](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/docker/rabbitmq/rabbitmq-proxy.conf)):** Nginx intermedio (`vidasalud-rabbitmq-proxy`, puerto `15672:80`) que redirige `/rabbitmq` → `/rabbitmq/` (`301`) y reinyecta el segmento `%2F` (vhost `/`) cuando API Gateway HTTP API lo elimina al enrutar vistas de colas, exchanges, bindings y vhost.
- **Topología AMQP ([RabbitMQConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/RabbitMQConfig.java)):**
  - `vidasalud.direct.exchange` (`direct`) → `citas.agendamiento.queue` (`citas.crear`) y `citas.confirmacion.queue` (`citas.confirmar`).
  - `vidasalud.topic.exchange` (`topic`) → `notificaciones.auditoria.queue` (`vidasalud.notificacion.#`).
  - `vidasalud.dlx.exchange` (`direct`) → `citas.agendamiento.dlq` (`citas.agendamiento.dlq.rk`), `citas.confirmacion.dlq` (`citas.confirmacion.dlq.rk`), `notificaciones.auditoria.dlq` (`notificaciones.auditoria.dlq.rk`).
- **Confirmación y DLQ:** `AcknowledgeMode.MANUAL`, `default-requeue-rejected: false`, retry Spring AMQP (`max-attempts: 3`, backoff exponencial inicial `1000ms`). Ante errores de validación o fallos controlados (`FAIL-*` / `SIMULATE_FAIL`), los consumidores registran el evento en `vidasalud_dlq_events` vía [DlqAuditService.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/service/DlqAuditService.java) y ejecutan `basicNack(deliveryTag, false, false)`.

---

## 7. Clúster Apache Kafka, Telemetría y Kafka UI

- **Clúster Distribuido:** 3 nodos ZooKeeper (`vidasalud-zk-1..3`, quórum `2f+1`) + 3 brokers Kafka (`vidasalud-kafka-1..3`, listeners `INTERNAL :29092..29094` y `EXTERNAL :9092..9094`).
- **Tópicos ([KafkaTopicConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/KafkaTopicConfig.java)):**
  - `vidasalud.atenciones.stream`: `3` particiones, `replicationFactor = 3`, `min.insync.replicas = 2`, retención `604800000 ms` (`7 días`), `cleanup.policy = delete`.
  - `vidasalud.telemetria.stream`: `3` particiones, `replicationFactor = 3`, `min.insync.replicas = 2`, retención `259200000 ms` (`3 días`), `cleanup.policy = delete`.
- **Productores y Consumidores:**
  - `AtencionMetricaProducer` usa `specialty` como clave de particionado (`acks=all`, `enable.idempotence=true`); consumido por `AtencionMetricaConsumer` (`vidasalud-analitica-group`, `concurrency=3`).
  - `TelemetriaClinicaProducer` recibe eventos en vivo desde `RequestLoggingFilter` para peticiones `/api/**` y pruebas desde el simulador (`sourceComponent` o `partitionKey` personalizada); consumido por `TelemetriaClinicaConsumer` (`vidasalud-alertas-group`, alerta ante latencia `> 2000ms`, status `>= 500` o severidad `CRITICAL`).
  - [KafkaConsumerConfig.java](file:///Users/joscelynne/Documents/github/Cloud%20Native%20I/ms-vidasalud-bff/src/main/java/cl/duoc/vidasalud/bff/config/KafkaConsumerConfig.java) utiliza `ErrorHandlingDeserializer` en clave y valor, backoff `FixedBackOff(1000L, 3L)` y `DeadLetterPublishingRecoverer` hacia `<topic>.dlt`.
- **Kafka UI (`/kafka-ui/`):** `provectuslabs/kafka-ui` v0.7.2 conectado al clúster `VidaSalud-AWS` con autenticación Spring Security `AUTH_TYPE=LOGIN_FORM`.

---

## 8. RabbitMQ vs Apache Kafka en VidaSalud

| Dimensión | RabbitMQ (AMQP 0-9-1) | Apache Kafka (Event Streaming) |
|---|---|---|
| **Rol en VidaSalud** | Mensajería transaccional y notificaciones puntuales (`citas.crear`, `citas.confirmar`, `vidasalud.notificacion.#`). | Streaming continuo de analítica clínica (`atenciones.stream`) y telemetría operacional (`telemetria.stream`). |
| **Modelo de entrega** | Smart broker / push hacia consumidores con ACK/NACK manual por mensaje. | Log particionado distribuido; los consumidores leen por `offset` (pull) y conservan historial según retención (`3d`/`7d`). |
| **Enrutamiento y orden** | Exchanges `direct` y `topic` con routing keys y wildcards (`#`, `*`). | Orden garantizado por partición usando `partitionKey` (`specialty`, `sourceComponent`). |
| **Manejo de fallos** | `basicNack(requeue=false)` → `vidasalud.dlx.exchange` → `.dlq` + auditoría en `vidasalud_dlq_events`. | Reintentos `DefaultErrorHandler` → `DeadLetterPublishingRecoverer` hacia DLT (`*.dlt`) y replay mediante reset de offsets. |

---

## 9. Frontend SPA y Rutas Web (`frontend/src/app/router/AppRouter.tsx`)

| Ruta Web | Página | Roles Permitidos | Funcionalidades Clave |
|---|---|---|---|
| `/login` | `LoginPage` | Pública | Inicio de sesión con Microsoft Entra ID (`loginRedirect`). |
| `/dashboard` | `DashboardPage` | Autenticado (según rol) | `AdminDashboard`, `RecepcionistaDashboard`, `AuditorDashboard`, `PacienteDashboard`. |
| `/appointments` | `AppointmentsPage` | `Admin`, `Recepcionista`, `Paciente` | Listado filtrado por estado/dueño, modal de agendamiento y confirmación. |
| `/catalog` | `CatalogPage` | `Admin`, `Recepcionista` | Catálogo real de especialidades médicas desde RDS. |
| `/reports` | `ReportsPage` | `Admin` | KPIs gerenciales y métricas reales desde RDS. |
| `/audit` | `AuditPage` | `Admin`, `Auditor` | Visor de logs de auditoría desde `vidasalud_audit_logs`. |
| `/admin/rabbitmq` | `RabbitMQAdminPage` | `Admin` | Gestión completa de colas, exchanges, bindings, test-publish, visor DLQ y enlace a `/rabbitmq/`. |
| `/admin/kafka` | `KafkaAdminPage` | `Admin` | Gestión de tópicos, detalle de particiones/ISR, edición de `retention.ms`, pausar/reanudar/resetear consumer groups, simulador y enlace a `/kafka-ui/`. |
| `/unauthorized` | `UnauthorizedPage` | Autenticado | Vista de denegación por falta de rol. |

---

## 10. Principios Arquitectónicos Aplicados

- **Seguridad:** Doble validación JWT (API Gateway + Spring Security), aislamiento por propietario (`patient_sub`), CORS explícito, secretos en AWS Secrets Manager y autenticación activa en Kafka UI / RabbitMQ Management.
- **Idempotencia:** Confirmación condicional atómica en PostgreSQL (`WHERE id = ? AND status = 'PENDING'`) para evitar duplicar eventos ante reintentos; productores Kafka con `acks=all` y `enable.idempotence=true`; migración `V4` idempotente (`IF NOT EXISTS`, `ON CONFLICT DO NOTHING`).
- **Resiliencia:** Clúster RabbitMQ de 2 nodos + 3 DLQs auditadas en BD; clúster Kafka de 3 brokers `RF=3` / `ISR` / `min.insync=2` + `DefaultErrorHandler` + DLT; `1 GB` de swap y límites de memoria por contenedor en las 3 EC2.
- **Escalabilidad:** Particionamiento Kafka (`3` particiones con `concurrency=3`), separación por capas detrás de ALB + API Gateway y prefetch controlado (`10`) en RabbitMQ.
- **Reproducibilidad:** Infraestructura versionada en Terraform (`terraform plan` en estado zero-drift), Compose unificado (`docker-compose.messaging.yml`), imágenes Docker inmutables en ECR (`bff:v3`, `frontend:v4`) y esquema versionado con Flyway.
