# Terraform - VidaSalud Infrastructure as Code

**Versión**: 1.0  
**Proveedor**: AWS  
**Terraform**: >= 1.0  
**Última Actualización**: 30 de Noviembre de 2026

---

## 📋 Descripción

Este directorio contiene la **Infrastructure as Code (IaC)** completa para desplegar la arquitectura de **VidaSalud** en AWS usando Terraform. Permite reproducir toda la infraestructura con un solo comando.

---

## 🏗️ Componentes Incluidos

### **Red (Networking)**
- ✅ VPC (10.0.0.0/16)
- ✅ 2 Subnets públicas (ALB + NAT)
- ✅ 2 Subnets privadas (EC2)
- ✅ 2 Subnets de BD (RDS/MQ)
- ✅ Internet Gateway + NAT Gateways
- ✅ Route Tables con rutas apropiadas

### **Load Balancing**
- ✅ Application Load Balancer (ALB)
- ✅ Target Groups (Frontend + BFF)
- ✅ Health Checks automáticos
- ✅ Listener HTTP (80)

### **Base de Datos**
- ✅ RDS PostgreSQL 16
- ✅ Multi-AZ (High Availability)
- ✅ Automated backups (7 días por defecto)
- ✅ Encrypted storage
- ✅ DB Subnet Group
- ✅ CloudWatch Logs integration

### **Message Broker**
- ✅ AWS MQ (RabbitMQ 3.13)
- ✅ Single-broker deployment
- ✅ CloudWatch Logs integration
- ✅ Credentials en Secrets Manager

### **Container Registry**
- ✅ ECR para Frontend
- ✅ ECR para BFF
- ✅ Image scanning on push
- ✅ Lifecycle policies (cleanup automático)

### **Security**
- ✅ Security Groups con acceso restringido
- ✅ IAM Roles y Policies
- ✅ Secrets Manager para credenciales
- ✅ Encryption en RDS y S3

### **Monitoring**
- ✅ CloudWatch Log Groups
- ✅ SNS Topic para alertas
- ✅ CloudWatch Logs integration con RDS/MQ

### **Storage**
- ✅ S3 bucket para backups
- ✅ Versioning habilitado
- ✅ Public access bloqueado

---

## 🚀 Instalación y Uso

### **Requisitos Previos**

```bash
# 1. Terraform instalado
terraform --version
# Terraform v1.0 o superior

# 2. AWS CLI configurado
aws configure
# Proporcionar: AWS Access Key ID, Secret Access Key, Region, Output format

# 3. Credenciales válidas (nuevas, no del lab expirado)
aws sts get-caller-identity
# { "UserId": "...", "Account": "...", "Arn": "..." }

# 4. Permisos suficientes
# - EC2, RDS, MQ, ALB, IAM, ECR, CloudWatch, Secrets Manager, S3, SNS
```

### **Paso 1: Inicializar Terraform**

```bash
cd terraform

# Descargar plugins de AWS
terraform init

# Verificar configuración
terraform validate
```

### **Paso 2: Planificar Despliegue**

**Para desarrollo**:
```bash
terraform plan -var-file="dev.tfvars" -out=tfplan
```

**Para producción**:
```bash
terraform plan -var-file="prod.tfvars" -out=tfplan
```

Esto muestra todos los recursos que serán creados.

### **Paso 3: Aplicar Cambios**

```bash
# Aplicar desde plan
terraform apply tfplan

# O directamente (sin plan)
terraform apply -var-file="dev.tfvars"

# Escribir "yes" cuando se pida confirmación
```

### **Paso 4: Verificar Despliegue**

```bash
# Ver outputs
terraform output

# Ver ALB DNS
terraform output alb_dns_name

# Ver endpoint RDS
terraform output rds_endpoint

# Ver MQ broker
terraform output mq_broker_id
```

---

## 📊 Outputs Importantes

Una vez desplegado, tendrás acceso a:

```bash
# ALB (acceso a aplicación)
export ALB_DNS=$(terraform output -raw alb_dns_name)
curl http://$ALB_DNS

# RDS (conexión a BD)
export RDS_ENDPOINT=$(terraform output -raw rds_address)
psql -h $RDS_ENDPOINT -U vidasalud_admin -d vidasalud

# MQ (conexión a RabbitMQ)
export MQ_ENDPOINT=$(terraform output -raw mq_primary_amqp_endpoint)
# Usuario: vidasalud_amqp
# Contraseña: (guardada en AWS Secrets Manager)

# Secretos
aws secretsmanager get-secret-value --secret-id vidasalud/rds/prod
aws secretsmanager get-secret-value --secret-id vidasalud/mq/prod
```

---

## 📁 Estructura de Archivos

```
terraform/
├── main.tf                 # Configuración principal
├── variables.tf            # Definición de variables
├── outputs.tf              # Outputs después del despliegue
├── backend.tf              # Backend remoto (S3) - opcional
├── dev.tfvars              # Variables para desarrollo
├── prod.tfvars             # Variables para producción
├── README.md               # Este archivo
└── .terraform/             # Generado por `terraform init`
    └── providers/
```

---

## 🔧 Personalización

### **Cambiar Región**

```bash
terraform plan -var-file="dev.tfvars" -var="aws_region=us-east-1"
```

### **Cambiar Tamaño de Instancias**

Editar `dev.tfvars`:
```hcl
rds_instance_class = "db.t3.medium"  # De micro a medium
mq_instance_type   = "mq.t3.small"   # De micro a small
```

### **Cambiar CIDR Blocks**

Editar `variables.tf`:
```hcl
variable "vpc_cidr" {
  default = "10.1.0.0/16"  # Cambiar de 10.0.0.0/16
}
```

### **Restricción de SSH**

**IMPORTANTE para producción**: Cambiar `allowed_ssh_cidrs`:

```hcl
# ❌ Nunca en producción
allowed_ssh_cidrs = ["0.0.0.0/0"]

# ✅ Reemplazar con tu IP
allowed_ssh_cidrs = ["203.0.113.42/32"]  # Tu IP pública
```

Obtener tu IP:
```bash
curl https://checkip.amazonaws.com
```

---

## 📝 Variables Disponibles

### **Network**
| Variable | Defecto | Descripción |
|----------|---------|-------------|
| `aws_region` | us-west-2 | Región AWS |
| `vpc_cidr` | 10.0.0.0/16 | CIDR del VPC |
| `public_subnets` | [...] | CIDRs públicos |
| `private_subnets` | [...] | CIDRs privados |
| `database_subnets` | [...] | CIDRs de BD |

### **RDS**
| Variable | Defecto | Descripción |
|----------|---------|-------------|
| `rds_instance_class` | db.t3.small | Clase de instancia |
| `rds_storage_gb` | 20 | Almacenamiento (GB) |
| `rds_multi_az` | true | Multi-AZ |
| `backup_retention_days` | 7 | Retención de backups |
| `db_name` | vidasalud | Nombre de BD |

### **MQ**
| Variable | Defecto | Descripción |
|----------|---------|-------------|
| `mq_instance_type` | mq.t3.micro | Tipo de instancia |
| `mq_username` | vidasalud_amqp | Usuario AMQP |

### **Monitoring**
| Variable | Defecto | Descripción |
|----------|---------|-------------|
| `alert_email` | "" | Email para alertas SNS |
| `log_retention_days` | 7 | Retención de logs |

---

## 🔄 Ciclo de Vida de Terraform

### **Ver Estado Actual**

```bash
terraform show

# Ver recursos específicos
terraform state list
terraform state show aws_db_instance.main
```

### **Cambiar Recursos**

```bash
# 1. Modificar variables
vi dev.tfvars

# 2. Planificar cambios
terraform plan -var-file="dev.tfvars"

# 3. Aplicar
terraform apply -var-file="dev.tfvars"
```

### **Destruir Infraestructura**

⚠️ **CUIDADO**: Esto elimina TODO.

```bash
# Listar qué se eliminará
terraform destroy -var-file="dev.tfvars" -auto-approve

# Con confirmación
terraform destroy -var-file="dev.tfvars"
# Escribir "yes" cuando se pida
```

---

## 🛡️ Mejores Prácticas

### **1. Usar Backend Remoto**

Descomentar en `backend.tf`:
```hcl
backend "s3" {
  bucket         = "vidasalud-terraform-state"
  key            = "prod/terraform.tfstate"
  region         = "us-west-2"
  encrypt        = true
  dynamodb_table = "terraform-locks"
}
```

Luego:
```bash
terraform init -upgrade
```

### **2. Versionado de Estado**

```bash
# Ver historial
aws s3api list-object-versions --bucket vidasalud-terraform-state

# Recuperar versión antigua
aws s3api get-object --bucket vidasalud-terraform-state --key prod/terraform.tfstate --version-id <VERSION_ID> terraform.tfstate.old
```

### **3. Locks Automáticos**

Con DynamoDB, múltiples usuarios no pueden aplicar cambios simultáneamente.

### **4. Validación Pre-Despliegue**

```bash
terraform validate
terraform fmt -check
```

### **5. Sensiblizar Outputs**

Variables sensibles son marcadas automáticamente:
```bash
terraform output -json | jq '.rds_username'
# Muestra *** (censurado)
```

---

## 🚨 Troubleshooting

### **Error: "AuthFailure"**

```
Error: Error creating DB instance: InvalidParameterValue: 
  The parameter DBInstanceIdentifier can only contain alphanumeric 
  characters and hyphens.
```

**Solución**: El nombre de proyecto contiene caracteres inválidos.

```bash
# Validar
terraform validate

# Cambiar en variables.tf
variable "project_name" {
  default = "vidasalud-prod"  # Sin espacios ni caracteres especiales
}
```

### **Error: "Insufficient Capacity"**

```
Error: Error creating NAT Gateway: InsufficientAddressCapacity
```

**Solución**: La región está saturada. Cambiar región.

```bash
terraform destroy -var-file="dev.tfvars" -auto-approve
# Cambiar aws_region en tfvars
terraform apply -var-file="dev.tfvars"
```

### **Error: "Access Denied"**

```
Error: Error creating DB Subnet Group: 
  User: arn:aws:iam::123456789012:user/deploy is not authorized
```

**Solución**: Faltan permisos IAM. Adicionar políticas:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "rds:*",
        "ec2:*",
        "mq:*",
        "ecr:*",
        "logs:*",
        "secretsmanager:*",
        "iam:*",
        "s3:*",
        "sns:*"
      ],
      "Resource": "*"
    }
  ]
}
```

---

## 📊 Costos Estimados

**Desarrollo** (db.t3.micro, mq.t3.micro):
- RDS: ~$15-20/mes
- MQ: ~$10-15/mes
- ALB: ~$15/mes
- EC2: Depende de horas
- **Total**: ~$40-50/mes

**Producción** (db.t3.small, mq.t3.small, Multi-AZ):
- RDS Multi-AZ: ~$50-60/mes
- MQ: ~$30-40/mes
- ALB: ~$15/mes
- EC2: Depende de horas
- **Total**: ~$95-115/mes

---

## 🔗 Recursos Útiles

- [Terraform AWS Provider](https://registry.terraform.io/providers/hashicorp/aws/latest/docs)
- [AWS Terraform Best Practices](https://docs.aws.amazon.com/whitepapers/latest/terraform-on-aws/terraform-on-aws.html)
- [Terraform State Management](https://developer.hashicorp.com/terraform/language/state)

---

## 📝 Notas Finales

1. **Siempre planificar primero**: `terraform plan` antes de `terraform apply`
2. **Usar variables sensitivas**: Nunca guardar credenciales en código
3. **Backend remoto en producción**: State en S3 con DynamoDB locks
4. **Versionado**: Guardar archivos `.tf` en Git
5. **Documentación**: Mantener README actualizado

---

## 👤 Responsable

**Proyecto**: VidaSalud  
**Examen**: DSY1107 Cloud Native I  
**Creado**: 30 de Noviembre de 2026  

---

**¡LISTO PARA DESPLIEGUE! 🚀**
