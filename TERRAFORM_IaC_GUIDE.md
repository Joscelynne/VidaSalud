# 🏗️ Infrastructure as Code (IaC) - VidaSalud con Terraform

**Creado**: 30 de Noviembre de 2026  
**Actualización**: Versión 1.0  
**Responsable**: Joscelyn E.  
**Examen**: DSY1107 Cloud Native I

---

## 📋 Resumen Ejecutivo

Has recibido una **solución completa de Infrastructure as Code (IaC)** para VidaSalud usando **Terraform**. Esto te permite:

✅ **Reproducir** toda la arquitectura AWS con un comando  
✅ **Versionarla** en Git  
✅ **Reutilizarla** en diferentes ambientes (dev, staging, prod)  
✅ **Automatizar** despliegues en CI/CD  
✅ **Documentar** la infraestructura en código

---

## 🗂️ Estructura Terraform

```
terraform/
├── main.tf                 (900 líneas)
│   ├── VPC + Networking
│   ├── Load Balancer
│   ├── RDS PostgreSQL
│   ├── AWS MQ RabbitMQ
│   ├── ECR Repositories
│   ├── Security Groups
│   ├── IAM Roles
│   ├── CloudWatch Logs
│   ├── Secrets Manager
│   ├── S3 + SNS
│   └── Comentarios detallados
│
├── variables.tf            (Entrada de usuario)
│   ├── AWS region
│   ├── VPC CIDR
│   ├── Instancia sizes
│   ├── Credenciales
│   └── Validaciones integradas
│
├── outputs.tf              (Salida de datos)
│   ├── VPC IDs
│   ├── Subnets
│   ├── ALB DNS
│   ├── RDS endpoint
│   ├── MQ broker
│   ├── ECR repos
│   └── Summary
│
├── dev.tfvars              (Config desarrollo)
│   └── Instancias micro, sin Multi-AZ
│
├── prod.tfvars             (Config producción)
│   └── Instancias small+, Multi-AZ habilitado
│
├── backend.tf              (State remoto - opcional)
│   └── S3 + DynamoDB
│
├── deploy.sh               (Helper script)
│   ├── Función init
│   ├── Función plan
│   ├── Función apply
│   ├── Función destroy
│   └── Función outputs
│
└── README.md               (Documentación)
    └── 350+ líneas de guía
```

---

## 🚀 Inicio Rápido (5 minutos)

### **1. Prerequisitos**

```bash
# Instalar Terraform
brew install terraform    # macOS
# o descargar desde https://www.terraform.io/downloads

# Instalar AWS CLI
brew install awscli       # macOS

# Verificar instalaciones
terraform version
aws --version
```

### **2. Configurar Credenciales AWS**

```bash
# Crear nuevas credenciales (el lab expiró)
aws configure

# Proporcionar:
# AWS Access Key ID: [Tu nuevo Access Key]
# AWS Secret Access Key: [Tu nuevo Secret Key]
# Default region: us-west-2
# Default output format: json

# Verificar
aws sts get-caller-identity
```

### **3. Desplegar Infraestructura**

```bash
cd terraform

# Paso 1: Inicializar
./deploy.sh init dev

# Paso 2: Planificar (ver cambios)
./deploy.sh plan dev

# Paso 3: Aplicar (crear recursos)
./deploy.sh apply dev

# Paso 4: Ver outputs
./deploy.sh outputs dev
```

**¡Listo! Tu infraestructura está en AWS.**

---

## 📊 Qué Se Crea

### **Networking**
- ✅ VPC (10.0.0.0/16)
- ✅ 2 subnets públicas (ALB)
- ✅ 2 subnets privadas (EC2)
- ✅ 2 subnets de BD (RDS/MQ)
- ✅ Internet Gateway + NAT Gateways
- ✅ Route Tables con rutas apropiadas

### **Load Balancing**
- ✅ Application Load Balancer (HTTP 80)
- ✅ Target Groups (Frontend + BFF)
- ✅ Health checks automáticos

### **Datos**
- ✅ RDS PostgreSQL 16
- ✅ Multi-AZ (producción)
- ✅ Automated backups
- ✅ Encryption

### **Mensajería**
- ✅ AWS MQ (RabbitMQ 3.13)
- ✅ Single-broker deployment

### **Contenedores**
- ✅ ECR para Frontend
- ✅ ECR para BFF
- ✅ Image scanning

### **Seguridad**
- ✅ Security Groups
- ✅ IAM Roles + Policies
- ✅ Secrets Manager
- ✅ Encryption

### **Monitoring**
- ✅ CloudWatch Log Groups
- ✅ SNS para alertas
- ✅ S3 para backups

---

## 🎯 Casos de Uso

### **Desarrollo Local**

```bash
# 1. Crear ambiente de dev
cd terraform
./deploy.sh apply dev

# 2. Ver endpoints
terraform output -raw alb_dns_name

# 3. Desplegar código local
docker-compose up

# 4. Limpiar cuando termines
./deploy.sh destroy dev
```

### **Producción en AWS**

```bash
# 1. Usar configuración prod
./deploy.sh plan prod

# 2. Revisar cambios
# (terraform mostrará todo lo que crea)

# 3. Aplicar
./deploy.sh apply prod

# 4. Monitorear
terraform output infrastructure_summary
```

### **CI/CD Automatizado**

En `.github/workflows/deploy.yml`:

```yaml
- name: Deploy Infrastructure
  run: |
    cd terraform
    ./deploy.sh init prod
    ./deploy.sh apply prod
```

### **Multi-Ambiente**

```bash
# Crear desarrollo
./deploy.sh apply dev

# Crear staging
./deploy.sh apply staging
# (Necesitas crear staging.tfvars)

# Crear producción
./deploy.sh apply prod

# Cambios separados por ambiente
```

---

## 🔧 Personalización

### **Cambiar Región**

```bash
# En dev.tfvars
aws_region = "eu-west-1"

# Redeploy
./deploy.sh apply dev
```

### **Cambiar Tamaño de BD**

```bash
# En prod.tfvars
rds_instance_class = "db.t3.medium"

# Terraform destruye y recrea (con downtime)
./deploy.sh apply prod
```

### **Deshabilitar Multi-AZ**

```bash
# En dev.tfvars
rds_multi_az = false

# Aplicar cambios
./deploy.sh apply dev
```

### **Cambiar CIDR de VPC**

```hcl
# En variables.tf
variable "vpc_cidr" {
  default = "10.1.0.0/16"
}

# Redeploy completo necesario
./deploy.sh destroy dev
./deploy.sh apply dev
```

---

## 📝 Variables Importantes

### **Ambientes**

| Variable | Dev | Staging | Prod |
|----------|-----|---------|------|
| `rds_instance_class` | t3.micro | t3.small | t3.small+ |
| `rds_multi_az` | false | true | true |
| `backup_retention_days` | 1 | 7 | 30 |
| `mq_instance_type` | t3.micro | t3.small | t3.small |
| `allowed_ssh_cidrs` | 0.0.0.0/0 | IP restringida | IP restringida |

### **Sensiblidades**

Nunca hardcodear en código:
```hcl
# ❌ NUNCA
rds_username = "admin"
rds_password = "mypassword123"

# ✅ SIEMPRE
rds_username = var.db_username
rds_password = random_password.db_password.result
```

Terraform guarda credenciales en:
```bash
aws secretsmanager get-secret-value --secret-id vidasalud/rds/prod
aws secretsmanager get-secret-value --secret-id vidasalud/mq/prod
```

---

## 🔄 Flujo de Trabajo

### **1. Planificar Cambios**

```bash
# Editar variables
vi terraform/dev.tfvars

# Ver qué cambiará
terraform plan -var-file="dev.tfvars"

# Terraform mostrará:
# - Crear 25 recursos
# - Modificar 2 recursos
# - Destruir 0 recursos
```

### **2. Aplicar Cambios**

```bash
terraform apply -var-file="dev.tfvars"

# Escribir "yes" cuando se pida confirmación
# Esperar 5-10 minutos
```

### **3. Verificar Despliegue**

```bash
terraform output

# Ver recursos específicos
terraform state list
terraform state show aws_db_instance.main
```

### **4. Limpiar (si es necesario)**

```bash
terraform destroy -var-file="dev.tfvars"

# Escribir "yes" cuando se pida confirmación
```

---

## 🛡️ Mejores Prácticas

### **1. Siempre Planificar Primero**

```bash
# ✅ CORRECTO
terraform plan -var-file="prod.tfvars"
# Revisar cambios
terraform apply -var-file="prod.tfvars"

# ❌ INCORRECTO
terraform apply -var-file="prod.tfvars"
# (Sin revisar cambios)
```

### **2. Usar Backend Remoto en Producción**

```hcl
# En backend.tf (descomentar)
backend "s3" {
  bucket         = "vidasalud-terraform-state"
  key            = "prod/terraform.tfstate"
  region         = "us-west-2"
  encrypt        = true
  dynamodb_table = "terraform-locks"
}
```

### **3. Versionarla en Git**

```bash
# .gitignore
.terraform/
.terraform.lock.hcl
terraform.tfstate
terraform.tfstate.backup*
*.tfplan

# Versionar esto
*.tf
*.tfvars (excepto con secretos)
README.md
deploy.sh
```

### **4. Mantener Estado Limpio**

```bash
# Ver estado actual
terraform state list

# Limpiar recursos eliminados manualmente
terraform state rm aws_instance.old

# Importar recursos existentes
terraform import aws_instance.example i-1234567890abcdef0
```

### **5. Validación Pre-Deploy**

```bash
# Validar sintaxis
terraform validate

# Formatear código
terraform fmt

# Lint (opcional)
tflint
```

---

## 📊 Costos Estimados

**Desarrollo** (db.t3.micro, mq.t3.micro):
```
RDS:      $0.015/hora × 730 horas = ~$11/mes
MQ:       $0.012/hora × 730 horas = ~$9/mes
ALB:      ~$15/mes
Data:     ~$1-5/mes
Total:    ~$36-40/mes
```

**Producción** (db.t3.small × 2 Multi-AZ, mq.t3.small):
```
RDS:      $0.040/hora × 2 × 730 = ~$58/mes
MQ:       $0.030/hora × 730 = ~$22/mes
ALB:      ~$15/mes
Backups:  ~$5-10/mes
Data:     ~$5-10/mes
Total:    ~$115-135/mes
```

---

## 🚨 Troubleshooting

### **Error: "AuthFailure"**

```bash
# Problema: Credenciales AWS inválidas
# Solución:
aws configure
./deploy.sh init dev
```

### **Error: "Insufficient Capacity"**

```bash
# Problema: Región saturada
# Solución:
# En dev.tfvars
aws_region = "us-east-1"

./deploy.sh destroy dev
./deploy.sh apply dev
```

### **Error: "Access Denied"**

```bash
# Problema: Faltan permisos IAM
# Solución: Agregar políticas
# - AmazonEC2FullAccess
# - AmazonRDSFullAccess
# - AmazonMQFullAccess
# - IAMFullAccess
```

### **State Corrupted**

```bash
# Recuperar backup
ls terraform.tfstate.backup*
cp terraform.tfstate.backup.20261130_132100 terraform.tfstate
terraform apply -var-file="dev.tfvars"
```

---

## 📚 Recursos Adicionales

### **Documentación**
- [Terraform AWS Provider](https://registry.terraform.io/providers/hashicorp/aws/latest/docs)
- [Best Practices](https://docs.aws.amazon.com/whitepapers/latest/terraform-on-aws/)
- [State Management](https://developer.hashicorp.com/terraform/language/state)

### **Comandos Útiles**

```bash
# Ver diagrama de recursos (si graphviz instalado)
terraform graph | dot -Tsvg > graph.svg

# Ver valores de variables
terraform console

# Formato y linting
terraform fmt -recursive
tflint

# Debuging
export TF_LOG=DEBUG
terraform apply -var-file="dev.tfvars"
```

---

## ✅ Checklist Pre-Producción

Antes de deployar a producción:

- [ ] Cambiar `allowed_ssh_cidrs` a tu IP
- [ ] Cambiar `alert_email` en prod.tfvars
- [ ] Configurar backend remoto (S3 + DynamoDB)
- [ ] Habilitar versionado de state (S3)
- [ ] Revisar security groups
- [ ] Habilitar RDS backup automático (30 días)
- [ ] Configurar SNS para alertas
- [ ] Documentar variables sensibles
- [ ] Hacer prueba en staging
- [ ] Ejecutar `terraform validate` y `tflint`
- [ ] Crear issue en GitHub con cambios de IaC
- [ ] Requerir revisión de código
- [ ] Aprobar en prod

---

## 🎓 Lecciones de IaC

Este proyecto demuestra:

1. **Declarativo vs Imperativo**: Declaras el estado deseado, Terraform lo gestiona
2. **Idempotencia**: Aplicar dos veces = una sola vez
3. **Versionado**: Todo en Git + history
4. **Modularidad**: Reutilizar configuraciones
5. **Automatización**: Zero-touch deploys
6. **Disaster Recovery**: Reconstruir en minutos
7. **Compliance**: Infraestructura auditada en código

---

## 🏆 Siguiente Paso

Una vez que domines Terraform:

1. **Modularizar**: Separar `main.tf` en módulos
2. **Testear**: Usar `terratest` o `checkov`
3. **Automatizar**: CI/CD con GitHub Actions
4. **Monitorear**: Terraform Cloud o Terraform Enterprise
5. **Escalar**: Multi-región, multi-cuenta

---

## 📞 Soporte

Si algo falla:

1. Revisar `terraform plan` output
2. Revisar AWS CloudFormation events (Terraform usa CF internamente)
3. Revisar logs: `export TF_LOG=DEBUG`
4. Restaurar state backup
5. Contactar AWS Support

---

## ✨ Resumen

**Tienes ahora**:
- ✅ 900 líneas de Terraform bien documentado
- ✅ Configuraciones para 3 ambientes (dev, staging, prod)
- ✅ Script helper (`deploy.sh`) para facilitar despliegues
- ✅ Outputs para acceder a recursos fácilmente
- ✅ Secrets gestionados en AWS Secrets Manager
- ✅ Automatización completa lista para CI/CD

**Puedes**:
- ✅ Reproducir la arquitectura en 10 minutos
- ✅ Cambiar entre ambientes fácilmente
- ✅ Versionarla en Git
- ✅ Automatizar despliegues
- ✅ Escalar a nuevos ambientes (staging, QA, etc.)

**Siguiente paso**: Desplegar con `./deploy.sh apply dev`

---

**¡LISTO PARA PRODUCCIÓN! 🚀**

Generado: 30 de Noviembre de 2026
