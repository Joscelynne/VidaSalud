# VidaSalud — Plataforma Cloud Clínica (AWS + Entra ID + RabbitMQ + Apache Kafka)

Plataforma Cloud Native de agendamiento, recepción, notificaciones y analítica clínica desarrollada con **React 19 (Vite + TypeScript + MSAL)**, **Spring Boot 3.4.3 (Java 21)** como Backend For Frontend (**BFF**), base de datos **PostgreSQL 16 (AWS RDS)**, mensajería transaccional en **clúster RabbitMQ de 2 nodos**, streaming distribuido en **Apache Kafka (3 ZooKeeper + 3 brokers)** e infraestructura gestionada con **Terraform** en **AWS (`us-east-1`)**.

> Para el detalle técnico completo de arquitectura, endpoints, topologías AMQP/Kafka, esquema Flyway V1–V4 y operación en AWS, revisa **[docs/DOCUMENTACION_TECNICA_VIDASALUD.md](docs/DOCUMENTACION_TECNICA_VIDASALUD.md)**.

---

## Arquitectura General

```mermaid
flowchart TD
    User["Usuario / Navegador"] -->|"OAuth 2.0 / OIDC (PKCE)"| Entra["Microsoft Entra ID (IDaaS)"]
    User -->|"HTTPS + Bearer JWT"| APIGW["AWS API Gateway HTTP API (JWT Authorizer)"]
    APIGW -->|"ANY / y SPA / UIs"| ALB["AWS Application Load Balancer"]
    APIGW -->|"GET/POST/PUT/PATCH/DELETE /api/{proxy+}"| ALB
    ALB -->|"/"| FE["EC2 Frontend (Nginx + React 19)"]
    ALB -->|"/api/* y /actuator/*"| BFF["EC2 BFF (Spring Boot 3.4.3)"]
    ALB -->|"/rabbitmq/*"| RMQProxy["Nginx %2F Proxy -> RabbitMQ 2 Nodos"]
    ALB -->|"/kafka-ui/*"| KUI["Kafka UI (LOGIN_FORM)"]
    BFF -->|"JdbcTemplate + Flyway V1-V4"| RDS["AWS RDS PostgreSQL 16.13"]
    BFF -->|"Spring AMQP (Manual ACK + DLQ)"| RMQ["Clúster RabbitMQ (rabbit@rabbitmq1 + rabbitmq2)"]
    BFF -->|"Spring Kafka (acks=all, idempotence)"| Kafka["Clúster Kafka (3 ZK + 3 Brokers)"]
```

---

## Stack Tecnológico Verificado

| Capa | Tecnologías y versiones en el proyecto |
|---|---|
| **Frontend SPA** | React `19.2.8`, TypeScript `~6.0.2`, Vite `8.2.2`, Tailwind CSS `4.3.3`, React Router `7.18.3`, `@azure/msal-react` `5.7.0`, Axios `1.20.0`, Nginx Alpine (`frontend/`) |
| **Backend BFF** | Java 21 LTS, Spring Boot `3.4.3`, Spring Security 6 (OAuth2 Resource Server JWT), Spring JDBC + Flyway, Spring AMQP, Spring for Apache Kafka, Actuator (`ms-vidasalud-bff/`) |
| **Base de Datos** | AWS RDS PostgreSQL `16.13` con 4 migraciones Flyway (`V1` a `V4`) |
| **Mensajería AMQP** | RabbitMQ `3.13.7` en clúster de 2 nodos (`rabbit@rabbitmq1`, `rabbit@rabbitmq2`) + proxy Nginx `/rabbitmq/` con preservación de `%2F` (`docker-compose.messaging.yml`) |
| **Streaming Kafka** | Apache Kafka (`confluentinc/cp-kafka:7.5.0`, 3 brokers) + ZooKeeper (`confluentinc/cp-zookeeper:7.5.0`, 3 nodos) + Kafka UI (`provectuslabs/kafka-ui:latest` v0.7.2 con `LOGIN_FORM`) |
| **Cloud & IaC** | Terraform (`>= 1.0`, AWS provider `~> 5.0`): VPC multi-AZ, API Gateway HTTP API v2 (JWT Authorizer), ALB, 3 EC2 (`t3.micro`, `t3.small`, `t3.medium`), RDS, ECR (`IMMUTABLE`), Secrets Manager, CloudWatch Logs y Alarmas |

---

## Estructura del Repositorio

```text
Cloud Native I/
├── docs/
│   ├── DOCUMENTACION_TECNICA_VIDASALUD.md  # Documentación técnica integral del sistema
│   └── kafka-admin-grupos.md               # Guía de administración de consumer groups
├── docker/
│   └── rabbitmq/                           # Configs de clúster, path_prefix y proxy Nginx %2F
├── frontend/                               # Aplicación SPA React 19 + MSAL + Nginx
│   ├── src/
│   │   ├── app/router/                     # AppRouter con ProtectedRoute y RoleGuard
│   │   ├── auth/                           # Configuración MSAL (Entra ID)
│   │   ├── components/                     # Navbar, Sidebar y Dashboards por rol
│   │   ├── contexts/                       # AuthContext (manejo de sesión y refresh)
│   │   ├── guards/                         # ProtectedRoute y RoleGuard
│   │   ├── pages/                          # Citas, Catálogo, Reportes, Auditoría, Admin AMQP/Kafka
│   │   └── services/                       # Interceptor Axios JWT y clientes REST
│   ├── Dockerfile
│   └── nginx.conf                          # Caché immutable, SPA fallback y 404 estricto
├── ms-vidasalud-bff/                       # Backend Spring Boot 3.4.3 (Java 21)
│   ├── src/main/java/cl/duoc/vidasalud/bff/
│   │   ├── config/                         # SecurityConfig, CorsConfig, RabbitMQConfig, KafkaTopic/ConsumerConfig
│   │   ├── consumer/                       # Consumidores RabbitMQ (ACK/NACK -> DLQ) y Kafka
│   │   ├── controller/                     # REST Controllers (/api/appointments, /notifications, /admin/*, etc.)
│   │   ├── dto/                            # DTOs REST, AMQP y Kafka
│   │   ├── event/                          # Eventos de dominio y streaming
│   │   ├── filter/                         # RequestLoggingFilter (X-Trace-Id + auditoría + telemetría)
│   │   ├── producer/                       # Productores RabbitMQ y Kafka
│   │   ├── security/                       # Handlers 401/403 JSON
│   │   └── service/                        # Lógica de negocio, persistencia JDBC y administración
│   ├── src/main/resources/
│   │   ├── application.yml                 # Configuración base
│   │   ├── application-prod.yml            # Perfil de producción (sql.init.mode=never)
│   │   └── db/migration/                   # Migraciones Flyway V1__ a V4__
│   └── pom.xml
├── terraform/                              # Infraestructura como Código (us-east-1)
│   ├── main.tf
│   ├── variables.tf
│   ├── outputs.tf
│   ├── dev.tfvars
│   ├── prod.tfvars
│   └── deploy.sh
├── docker-compose.messaging.yml            # Stack unificado RabbitMQ 2 nodos + Kafka 3 brokers + UIs
├── docker-compose.yml                      # Orquestación local base
├── docker-compose.kafka.yml                # Stack local Apache Kafka + Kafka UI
└── docker-compose.cluster.yml              # Definición de referencia clúster RabbitMQ 2 nodos
```

---

## Ejecución, Pruebas y Validación

### 1. Backend BFF (`ms-vidasalud-bff`)
```bash
# Ejecutar suite completa de pruebas (unitarias, seguridad y Testcontainers PostgreSQL/RabbitMQ)
mvn -f ms-vidasalud-bff/pom.xml test

# Empaquetar sin tests
mvn -f ms-vidasalud-bff/pom.xml clean package -DskipTests
```

### 2. Frontend (`frontend`)
```bash
cd frontend
npm ci
npm run lint     # Verificación estática con oxlint
npm run build    # Compilación TypeScript + Vite
```

### 3. Infraestructura AWS (`terraform`)
```bash
cd terraform
terraform init
terraform validate
terraform plan -var-file="dev.tfvars"
```

---

## Seguridad y Credenciales
- Las credenciales de base de datos y mensajería en AWS se gestionan mediante **AWS Secrets Manager** (`vidasalud/rds/prod` y `vidasalud/messaging/prod`) y **nunca** deben versionarse en el repositorio ni exponerse en demostraciones.
- El acceso a las APIs `/api/*` exige JWT Bearer emitido por Microsoft Entra ID validado en **doble capa** (API Gateway JWT Authorizer + Spring Security OAuth2 Resource Server).
- La consola **Kafka UI** (`/kafka-ui/`) está protegida con autenticación `LOGIN_FORM` y **RabbitMQ Management** (`/rabbitmq/`) opera con usuario administrador detrás del proxy HTTPS.
