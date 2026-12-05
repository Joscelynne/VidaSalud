# 📐 Arquitectura VidaSalud en AWS - Documento de Respaldo

**Fecha de Extracción**: 30 de Noviembre de 2026  
**Plataforma de Lab**: AWS Academy  
**Examen Transversal**: DSY1107 Cloud Native I  
**Estado**: Respaldo de arquitectura ante cierre de laboratorio por presupuesto

---

## 📋 Resumen Ejecutivo

Este documento documenta la arquitectura cloud-native de **VidaSalud** desplegada en AWS durante el laboratorio transversal DSY1107 Cloud Native I. Incluye:

- Topología de componentes principales
- Configuración de red y seguridad
- Mapeo de servicios AWS a componentes de aplicación
- Variables de entorno y configuraciones críticas
- Rutas de despliegue y CI/CD

---

## 🏛️ Arquitectura General de VidaSalud

```
┌─────────────────────────────────────────────────────────────────┐
│                     USUARIO / NAVEGADOR                         │
│                 (Cliente final con sesión HTTP)                 │
└──────────────────────────┬──────────────────────────────────────┘
                           │ HTTPS
                           ▼
┌─────────────────────────────────────────────────────────────────┐
│                      Azure AD / Entra ID                        │
│            (Proveedor de identidad central - Oauth2)            │
│  Responsable de: Autenticación, emisión de JWT, roles          │
└──────────────────────────┬──────────────────────────────────────┘
                           │ Access Token JWT Bearer
                           ▼
╔═════════════════════════════════════════════════════════════════╗
║          AWS Application Load Balancer (ALB)                     ║
║  - Termina TLS/SSL                                              ║
║  - Realiza host-based routing                                  ║
║  - Distribuye tráfico a instancias EC2 del frontend             ║
╚═════════════════════════════════════════════════════════════════╝
         │                                           │
         │ HTTP (interno VPC)                       │
         ▼                                           ▼
    ┌──────────────┐                           ┌──────────────┐
    │  Frontend    │                           │  Frontend    │
    │  EC2 - AZ1   │                           │  EC2 - AZ2   │
    │ React+Nginx  │                           │ React+Nginx  │
    │  :3000/80    │                           │  :3000/80    │
    └──────┬───────┘                           └──────┬───────┘
           │ Axios + JWT Bearer                      │
           └──────────────┬──────────────────────────┘
                          │ HTTPS / API Gateway
                          ▼
╔═════════════════════════════════════════════════════════════════╗
║          AWS API Gateway                                         ║
║  - Endpoint REST: /api/v1/*                                     ║
║  - Autenticador Lambda personalizado (validación JWT)           ║
║  - Rate limiting                                                 ║
╚═════════════════════════════════════════════════════════════════╝
                          │ HTTP (interno VPC)
                          ▼
╔═════════════════════════════════════════════════════════════════╗
║          BFF Spring Boot EC2                                     ║
║  - Spring Security 6 + OAuth2 Resource Server                  ║
║  - Validación JWT de Azure AD                                  ║
║  - Autorización basada en roles (Admin/Recepcionista/etc)      ║
║  - Endpoints REST protegidos                                    ║
║  - Spring AMQP Integration (Productor/Consumidor)              ║
║                                                                  ║
║  URLs internas:                                                 ║
║  - /api/appointments (crear citas)                              ║
║  - /api/admin/amqp/** (gestión de colas - solo Admin)           ║
║  - /actuator/health (health check ALB)                          ║
║  Puerto: 8080                                                   ║
╚═════════════════════════════════════════════════════════════════╝
         │                            │
         │ SQL JDBC                   │ AMQP
         ▼                            ▼
    ┌──────────────┐          ┌──────────────┐
    │ AWS RDS      │          │ AWS MQ       │
    │ PostgreSQL   │          │ RabbitMQ     │
    │              │          │ 3.13         │
    │ - Database:  │          │              │
    │   vidasalud  │          │ Exchanges:   │
    │ - Schema:    │          │  - direct    │
    │   public     │          │  - topic     │
    │ - Flyway V3  │          │  - dlx       │
    │   migrations │          │              │
    │              │          │ Queues (DLQ):│
    │ Port: 5432   │          │  - agend...  │
    │              │          │  - confirm...|
    │              │          │  - notif...  │
    │              │          │              │
    │ Backups: AWS │          │ Port: 5672   │
    │ RDS Snapshots│          │              │
    └──────────────┘          └──────────────┘
```

---

## 🌐 Componentes Principales en AWS

### 1. **Frontend - React 19 + Nginx en EC2**

| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | EC2 (mínimo 2 instancias en diferentes AZ) |
| **AMI** | Amazon Linux 2 / Ubuntu 24.04 LTS |
| **Tipo Instancia** | t3.small o t3.medium |
| **Puerto** | 80 (HTTP) / 443 (HTTPS vía ALB) |
| **Contenedor** | Docker + Nginx Alpine |
| **Proceso Build** | Multi-stage: Node.js 24 → Nginx |
| **Health Check** | GET /index.html → 200 OK |

**Componentes Frontend**:
- React 19 (`^19.2.8`)
- Vite (`^8.2.2`) para build
- TypeScript (`~6.0.2`)
- MSAL React (`@azure/msal-react` `^5.7.0`)
- React Router v7 (`^7.18.3`)
- Tailwind CSS v4 (`^4.3.3`)
- Axios con interceptor JWT Bearer automático

**Variables de Entorno** (en el Dockerfile o CloudFormation):
```env
VITE_AZURE_CLIENT_ID=<SPA_CLIENT_ID_AZURE_AD>
VITE_AZURE_TENANT_ID=<YOUR_TENANT_ID>
VITE_API_SCOPE=api://<BACKEND_CLIENT_ID>/access_as_user
VITE_API_GATEWAY_URL=https://api.vidasalud.aws (o IP pública del ALB/API Gateway)
```

---

### 2. **Backend BFF - Spring Boot 3.4.3 en EC2**

| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | EC2 (mínimo 2 instancias en diferentes AZ) |
| **AMI** | Amazon Linux 2 / Ubuntu 24.04 LTS |
| **Tipo Instancia** | t3.medium o t3.large |
| **Java Runtime** | Corretto 21 LTS (Amazon Linux 2) o Temurin 21 |
| **Puerto** | 8080 |
| **Contenedor** | Docker + JRE 21 Alpine |
| **Proceso Build** | CI/CD GitHub Actions → Maven Build → Docker Push ECR |
| **Health Check** | GET /actuator/health → 200 {"status":"UP"} |

**Stack Técnico**:
- **Spring Boot 3.4.3** (Java 21 LTS)
- **Spring Security 6** (OAuth2 Resource Server)
- **Spring AMQP** (Integración RabbitMQ)
- **JdbcTemplate** (Acceso a datos, sin JPA)
- **Flyway** (Migraciones automáticas DB)
- **Spring Boot Actuator** (Métricas, health checks)
- **Maven 3.9+**
- **Lombok**

**Variables de Entorno** (AWS Systems Manager Parameter Store o Secrets Manager):
```env
AZURE_TENANT_ID=<YOUR_TENANT_ID>
AZURE_API_CLIENT_ID=<BACKEND_CLIENT_ID_AZURE_AD>
SPRING_PROFILES_ACTIVE=prod
SERVER_PORT=8080

# Base de datos RDS PostgreSQL
SPRING_DATASOURCE_URL=jdbc:postgresql://<RDS_ENDPOINT>:5432/vidasalud
SPRING_DATASOURCE_USERNAME=vidasalud_prod
SPRING_DATASOURCE_PASSWORD=<SECURE_PASSWORD>
SPRING_SQL_INIT_MODE=never

# RabbitMQ / AWS MQ
SPRING_RABBITMQ_HOST=<AWS_MQ_BROKER_ENDPOINT>
SPRING_RABBITMQ_PORT=5672
SPRING_RABBITMQ_USERNAME=vidasalud_amqp
SPRING_RABBITMQ_PASSWORD=<SECURE_PASSWORD>
SPRING_RABBITMQ_VIRTUAL_HOST=/

# (Opcional) Kafka para EP5/EP6
SPRING_KAFKA_BOOTSTRAP_SERVERS=kafka1:9092,kafka2:9092,kafka3:9092
```

---

### 3. **Base de Datos - AWS RDS PostgreSQL**

| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | RDS (Relational Database Service) |
| **Motor** | PostgreSQL 16.x |
| **Instancia** | db.t3.small o db.t3.medium (Multi-AZ Standby) |
| **Puerto** | 5432 |
| **Almacenamiento** | 20-50 GB (SSD gp3) con auto-scaling |
| **Backup** | Automated, retención 7 días + snapshots manuales |
| **Seguridad** | Subnet privada, Security Group ingress solo desde BFF |

**Base de Datos y Schema**:
- Database: `vidasalud`
- Schema: `public`
- Usuario: `vidasalud_prod` (credenciales en AWS Secrets Manager)

**Tablas** (creadas por Flyway):
```sql
-- V1__create_appointment_table.sql
CREATE TABLE appointments (
    id SERIAL PRIMARY KEY,
    patient_id UUID NOT NULL,
    appointment_date TIMESTAMP,
    status VARCHAR(20),
    created_at TIMESTAMP DEFAULT NOW()
);

-- V2__migrate_existing_appointments.sql
-- (Migraciones adicionales)

-- V3__create_notifications_table.sql
CREATE TABLE notifications (
    id SERIAL PRIMARY KEY,
    event_type VARCHAR(50),
    payload JSONB,
    created_at TIMESTAMP DEFAULT NOW()
);
```

---

### 4. **Message Broker - AWS MQ (RabbitMQ 3.13)**

| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | Amazon MQ |
| **Broker** | RabbitMQ 3.13 |
| **Modo** | Single-broker (escalable a cluster en EP4) |
| **Puerto AMQP** | 5672 |
| **Management Console** | Puerto 15672 (acceso restringido) |
| **Almacenamiento** | Attached storage (mínimo 20 GB) |
| **Seguridad** | Subnet privada, credenciales en Secrets Manager |

**Topología AMQP**:
```
Exchanges (3):
  ├── vidasalud.direct.exchange (type: direct, durable: true)
  ├── vidasalud.topic.exchange (type: topic, durable: true)
  └── vidasalud.dlx.exchange (type: direct, durable: true)

Queues (6 durables):
  Principales:
    ├── citas.agendamiento.queue
    │   └── Bindings: vidasalud.direct.exchange (routing key: citas.agendar)
    ├── citas.confirmacion.queue
    │   └── Bindings: vidasalud.topic.exchange (routing key: citas.confirmacion.*)
    └── notificaciones.auditoria.queue
        └── Bindings: vidasalud.dlx.exchange (routing key: audit.*)

  Dead Letter Queues (3 con TTL/Retry):
    ├── citas.agendamiento.dlq
    ├── citas.confirmacion.dlq
    └── notificaciones.auditoria.dlq
```

**Producción de Eventos**:
- `AppointmentEventProducer` → `citas.agendamiento.queue`
- `AuditEventProducer` → `notificaciones.auditoria.queue`

**Consumo de Eventos**:
- `AppointmentCreationConsumer` (escucha citas.agendamiento.queue)
- `AppointmentConfirmationConsumer` (escucha citas.confirmacion.queue)
- `NotificationAuditConsumer` (escucha notificaciones.auditoria.queue)

**Acknowledgement Mode**: MANUAL
- `basicAck()` en éxito
- `basicNack(requeue=false)` en fallo (envía a DLQ)

---

### 5. **API Gateway & Load Balancing**

#### **Application Load Balancer (ALB)**:
| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | Elastic Load Balancing (ALB) |
| **Protocolo** | HTTP/HTTPS |
| **Listener** | 443 (HTTPS, certificado ACM) → Forward a instancias EC2 frontend:80 |
| **Target Group** | Frontend instances (health check /index.html) |
| **Subnets** | Públicas (mínimo 2 AZ) |
| **DNS** | vidasalud.aws.example.com (via Route 53) |

#### **API Gateway (opcional)**:
| Atributo | Valor |
|----------|-------|
| **Servicio AWS** | Amazon API Gateway |
| **Tipo** | REST |
| **Autenticador** | Custom Lambda (valida JWT de Azure AD) |
| **Backend** | BFF Spring Boot (EC2) |
| **Path Base** | /api/v1 |
| **Rate Limiting** | 10,000 RPS (personalizable) |

---

### 6. **Monitoreo y Logging**

#### **CloudWatch**:
```
Logs Group: /aws/vidasalud/frontend
Logs Group: /aws/vidasalud/bff
Logs Group: /aws/vidasalud/rabbitmq

Métricas Custom:
  - AppointmentCreated
  - MessageProcessed
  - AuthenticationFailed
  - HealthCheck
```

#### **CloudTrail**:
- Registro de auditoría de llamadas API
- Almacenamiento en S3
- Eventos críticos: IAM, RDS, MQ

---

## 🔐 Seguridad

### **Network Security Groups (AWS Security Groups)**:

```
Frontend SG (vidasalud-frontend-sg):
  Ingress:
    - 80 from ALB (10.0.0.0/8)
    - 443 from ALB (10.0.0.0/8)
  Egress:
    - All traffic (default)

BFF SG (vidasalud-bff-sg):
  Ingress:
    - 8080 from ALB (10.0.0.0/8)
    - 8080 from CloudWatch (AWS managed)
  Egress:
    - 5432 to RDS (10.0.0.0/8)
    - 5672 to MQ (10.0.0.0/8)
    - 443 to External (Azure AD, etc)

RDS SG (vidasalud-rds-sg):
  Ingress:
    - 5432 from BFF SG (vidasalud-bff-sg)
  Egress:
    - None (restrictivo)

MQ SG (vidasalud-mq-sg):
  Ingress:
    - 5672 from BFF SG (vidasalud-bff-sg)
  Egress:
    - None (restrictivo)
```

### **IAM Roles**:
```
Role: vidasalud-ec2-frontend-role
  Policies:
    - AmazonSSMManagedInstanceCore (Session Manager)
    - CloudWatchAgentServerPolicy
    - Custom: logs PutLogEvents to /aws/vidasalud/frontend

Role: vidasalud-ec2-bff-role
  Policies:
    - AmazonSSMManagedInstanceCore (Session Manager)
    - CloudWatchAgentServerPolicy
    - SecretsManager:GetSecretValue (para credenciales RDS/MQ)
    - Custom: logs PutLogEvents to /aws/vidasalud/bff
    - ECR:DescribeRepositories, ECR:GetAuthorizationToken

Role: vidasalud-codedeploy-role
  Policies:
    - CodeDeploy service role
    - EC2 instance access for deployments
```

### **Secrets Management**:
Almacenar en **AWS Secrets Manager**:
```
Secret: vidasalud/rds/prod
  - username: vidasalud_prod
  - password: <STRONG_PASSWORD>
  - engine: postgresql
  - host: <RDS_ENDPOINT>
  - port: 5432
  - dbname: vidasalud

Secret: vidasalud/mq/prod
  - username: vidasalud_amqp
  - password: <STRONG_PASSWORD>
  - hostname: <MQ_BROKER_ENDPOINT>
  - port: 5672

Secret: vidasalud/azure-ad/prod
  - tenant_id: <TENANT_ID>
  - client_id: <CLIENT_ID>
  - client_secret: <CLIENT_SECRET> (si es necesario)

Secret: vidasalud/jwt
  - signing_key: <RSA_PRIVATE_KEY_OR_SHARED_SECRET>
```

---

## 🚀 Pipeline CI/CD y Despliegue

### **Repositorio GitHub**:
- **Rama Principal**: `main`
- **Rama de Desarrollo**: `feature/agendamiento-notificaciones-rabbitmq`
- **Webhook**: Automático a AWS CodePipeline

### **Workflow GitHub Actions** (`.github/workflows/bff-ci-cd.yml`):

```yaml
name: BFF CI/CD

Triggers:
  - push a main (paths: ms-vidasalud-bff/**)
  - pull_request (para pruebas)

Jobs:
  1. Test (ubuntu-latest):
     - Setup Java 21 (Temurin)
     - mvn clean test -Dtest='!*IntegrationTest'
     - Resultado: PASS/FAIL

  2. Deploy (self-hosted vidasalud-ec2):
     - runs-on: [self-hosted, linux, x64, vidasalud-ec2]
     - Script: scripts/deploy-bff-ec2-runner.sh
     - Acciones:
       a. Git checkout
       b. mvn clean package -DskipTests
       c. docker build -t vidasalud-bff:${SHA} .
       d. docker tag vidasalud-bff:${SHA} ${ECR_REPO}/vidasalud-bff:latest
       e. docker push ${ECR_REPO}/vidasalud-bff:latest
       f. docker rm -f vidasalud-bff || true
       g. docker run -d --name vidasalud-bff ...
       h. Health check: curl http://localhost:8080/actuator/health
       i. Si falla: rollback a versión anterior (vidasalud-bff-rollback-${SHA})
```

### **Deployment Script** (`scripts/deploy-bff-ec2-runner.sh`):

```bash
#!/bin/bash

# 1. Checkout and build
cd /home/ec2-user/vidasalud
git pull origin main
mvn clean package -DskipTests

# 2. Build Docker image
docker build -t vidasalud-bff:${GITHUB_SHA} .

# 3. Push to ECR (Amazon Container Registry)
aws ecr get-login-password --region us-west-2 | \
  docker login --username AWS --password-stdin ${ECR_REPO}

docker tag vidasalud-bff:${GITHUB_SHA} ${ECR_REPO}/vidasalud-bff:latest
docker push ${ECR_REPO}/vidasalud-bff:latest

# 4. Deploy (Blue-Green or Rolling update)
docker rm -f vidasalud-bff-old || true
docker rename vidasalud-bff vidasalud-bff-old || true

docker run -d \
  --name vidasalud-bff \
  --restart unless-stopped \
  -p 8080:8080 \
  -e "SPRING_PROFILES_ACTIVE=prod" \
  -e "SPRING_DATASOURCE_URL=$(aws secretsmanager get-secret-value --secret-id vidasalud/rds/prod --query SecretString --output text | jq -r .host)" \
  ${ECR_REPO}/vidasalud-bff:latest

# 5. Health check
sleep 10
if curl -f http://localhost:8080/actuator/health; then
  echo "✅ Deployment successful"
  docker rm -f vidasalud-bff-old || true
else
  echo "❌ Health check failed, rolling back..."
  docker rm -f vidasalud-bff
  docker rename vidasalud-bff-old vidasalud-bff
  exit 1
fi
```

---

## 📊 Topología de VPC y Subnets

```
VPC: vidasalud-vpc (10.0.0.0/16)
├── Public Subnets (para ALB + NAT Gateway):
│   ├── 10.0.1.0/24 (AZ: us-west-2a)
│   ├── 10.0.2.0/24 (AZ: us-west-2b)
│
├── Private Subnets (para instancias EC2):
│   ├── 10.0.11.0/24 (AZ: us-west-2a) → Frontend + BFF
│   ├── 10.0.12.0/24 (AZ: us-west-2b) → Frontend + BFF
│
├── Database Subnets (para RDS / MQ):
│   ├── 10.0.21.0/24 (AZ: us-west-2a)
│   ├── 10.0.22.0/24 (AZ: us-west-2b)
│
├── Route Tables:
│   ├── Public RT: 0.0.0.0/0 → Internet Gateway (IGW)
│   ├── Private RT: 0.0.0.0/0 → NAT Gateway (en subnet pública)
│
└── Internet Gateway: vidasalud-igw
└── NAT Gateway: vidasalud-nat (en subnet pública 10.0.1.0/24)
```

---

## 📝 Configuración de Variables de Entorno

### **En EC2 Frontend**:
```bash
# /etc/environment o en docker-compose
export VITE_AZURE_CLIENT_ID="12345678-1234-1234-1234-123456789012"
export VITE_AZURE_TENANT_ID="common"
export VITE_API_SCOPE="api://87654321-4321-4321-4321-210987654321/access_as_user"
export VITE_API_GATEWAY_URL="https://api.vidasalud.aws"
```

### **En EC2 BFF**:
```bash
# AWS Systems Manager Parameter Store o en docker run -e
export AZURE_TENANT_ID="common"
export AZURE_API_CLIENT_ID="87654321-4321-4321-4321-210987654321"
export SPRING_PROFILES_ACTIVE="prod"
export SERVER_PORT="8080"

# Credenciales RDS (desde Secrets Manager)
export SPRING_DATASOURCE_URL="jdbc:postgresql://vidasalud-db.xxxxx.us-west-2.rds.amazonaws.com:5432/vidasalud"
export SPRING_DATASOURCE_USERNAME="vidasalud_prod"
export SPRING_DATASOURCE_PASSWORD="<SECURE_PASSWORD_FROM_SECRETS_MANAGER>"

# Credenciales MQ/RabbitMQ
export SPRING_RABBITMQ_HOST="b-xxxxx.mq.us-west-2.amazonaws.com"
export SPRING_RABBITMQ_PORT="5672"
export SPRING_RABBITMQ_USERNAME="vidasalud_amqp"
export SPRING_RABBITMQ_PASSWORD="<SECURE_PASSWORD_FROM_SECRETS_MANAGER>"
```

---

## 🔄 Flujos de Integración

### **Creación de Cita (Happy Path)**:
```
1. Usuario en Frontend (React)
   ├─ Autenticarse en Azure AD
   ├─ Obtener JWT access token
   └─ Invocar POST /api/appointments

2. BFF Spring Boot recibe
   ├─ Valida JWT (OAuth2 Resource Server)
   ├─ Autoriza rol (Recepcionista, Paciente, Admin)
   ├─ Guarda en RDS PostgreSQL
   └─ Publica evento en RabbitMQ (citas.agendamiento.queue)

3. Consumer procesa
   ├─ AppointmentCreationConsumer escucha
   ├─ Valida cita
   ├─ Publica evento de confirmación
   └─ ACK manual a RabbitMQ

4. Otra cola procesa (confirmación)
   ├─ AppointmentConfirmationConsumer
   ├─ Envía notificación (email/SMS)
   └─ ACK manual
```

### **Manejo de Errores y DLQ**:
```
Si un mensaje falla:
  1. Consumer intenta procesar
  2. Excepción capturada
  3. NACK con requeue=false
  4. Mensaje enrutado a Dead Letter Queue (DLQ)
  5. Administrativo revisa DLQ vía /api/admin/amqp/**
  6. Reintento manual o descarte
```

---

## 📈 Escalabilidad y High Availability

### **Frontend**:
- **Auto Scaling Group**: 2-4 instancias t3.small/medium
- **Health Checks**: ALB verifica /index.html cada 30s
- **DNS**: Route 53 (failover automático)

### **BFF**:
- **Auto Scaling Group**: 2-4 instancias t3.medium/large
- **Health Checks**: ALB verifica /actuator/health cada 30s
- **Canary Deployments**: Despliegue gradual (10% → 25% → 50% → 100%)

### **RDS**:
- **Multi-AZ**: Failover automático a réplica de espera
- **Read Replicas**: Para reportes y análisis
- **Backups**: Diarios + snapshots manuales (retención 30 días)

### **MQ/RabbitMQ**:
- **Single-broker** (escalable a cluster en EP4)
- **Durabilidad**: Mensajes persistidos en disco
- **Replicación**: Cluster de 3 nodos para EP4

---

## ✅ Checklist de Verificación

Antes de dar por completado el despliegue:

- [ ] ALB resuelve DNS y retorna 200 OK en / (frontend)
- [ ] Frontend carga y redirige a login Azure AD
- [ ] BFF responde en /actuator/health ({"status":"UP"})
- [ ] JWT se valida correctamente desde Azure AD
- [ ] Cita se crea en RDS (SELECT * FROM appointments WHERE...)
- [ ] Evento se publica en RabbitMQ (curl a API admin AMQP)
- [ ] Consumer procesa evento sin errores
- [ ] Logs aparecen en CloudWatch
- [ ] Métricas se recopilan en CloudWatch Metrics
- [ ] SecurityGroups y NACLs están configurados
- [ ] Certificado SSL en ACM es válido
- [ ] Secrets están en AWS Secrets Manager
- [ ] Roles IAM tienen permisos mínimos necesarios

---

## 📞 Contacto y Soporte

**Responsable**: Joscelyn E.  
**Examen**: DSY1107 Cloud Native I  
**Plataforma**: AWS Academy  
**Estado**: Laboratorio cerrado por presupuesto (Nov 30, 2026)

---

## 📚 Referencias

- [AWS RDS PostgreSQL](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/CHAP_PostgreSQL.html)
- [Amazon MQ / RabbitMQ](https://docs.aws.amazon.com/amazon-mq/latest/developer-guide/rabbit-getting-started.html)
- [Spring Boot 3 Security](https://spring.io/projects/spring-security)
- [Azure AD / Microsoft Entra ID](https://learn.microsoft.com/en-us/azure/active-directory/)
- [AWS ALB](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/)
- [CI/CD con GitHub Actions y AWS](https://docs.github.com/en/actions)

---

**Fin del Documento**
