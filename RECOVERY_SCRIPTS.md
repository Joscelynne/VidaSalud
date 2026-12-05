# 🔧 Scripts de Recuperación y Despliegue de VidaSalud en AWS

Este documento contiene todos los scripts necesarios para **recrear la arquitectura de VidaSalud desde cero en AWS** después del cierre del laboratorio.

---

## 📋 Requisitos Previos

Antes de ejecutar cualquier script, asegúrate de tener:

```bash
# 1. AWS CLI v2 instalado
aws --version

# 2. Credenciales configuradas (nuevas, no las del lab expirado)
aws configure

# 3. Variables de entorno críticas
export AWS_REGION="us-west-2"
export AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
export PROJECT_NAME="vidasalud"
export ENVIRONMENT="prod"

# 4. Clonado del repositorio
git clone <REPO_URL>
cd Cloud\ Native\ I
```

---

## 🚀 Script 1: Crear VPC y Subnets

**Archivo**: `scripts/01-setup-vpc.sh`

```bash
#!/bin/bash

set -e

# Variables
AWS_REGION="us-west-2"
PROJECT="vidasalud"
VPC_CIDR="10.0.0.0/16"

# Crear VPC
echo "Creando VPC..."
VPC_ID=$(aws ec2 create-vpc \
  --cidr-block $VPC_CIDR \
  --tag-specifications "ResourceType=vpc,Tags=[{Key=Name,Value=$PROJECT-vpc}]" \
  --region $AWS_REGION \
  --query 'Vpc.VpcId' \
  --output text)

echo "✅ VPC creada: $VPC_ID"

# Habilitar DNS
aws ec2 modify-vpc-attribute \
  --vpc-id $VPC_ID \
  --enable-dns-hostnames \
  --region $AWS_REGION

# Crear Internet Gateway
echo "Creando Internet Gateway..."
IGW_ID=$(aws ec2 create-internet-gateway \
  --tag-specifications "ResourceType=internet-gateway,Tags=[{Key=Name,Value=$PROJECT-igw}]" \
  --region $AWS_REGION \
  --query 'InternetGateway.InternetGatewayId' \
  --output text)

aws ec2 attach-internet-gateway \
  --vpc-id $VPC_ID \
  --internet-gateway-id $IGW_ID \
  --region $AWS_REGION

echo "✅ Internet Gateway creado: $IGW_ID"

# Crear Subnets Públicas
echo "Creando subnets públicas..."
PUBLIC_SUBNET_1=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.1.0/24" \
  --availability-zone "${AWS_REGION}a" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-public-1a}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

PUBLIC_SUBNET_2=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.2.0/24" \
  --availability-zone "${AWS_REGION}b" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-public-1b}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

echo "✅ Subnets públicas: $PUBLIC_SUBNET_1, $PUBLIC_SUBNET_2"

# Crear Subnets Privadas
echo "Creando subnets privadas..."
PRIVATE_SUBNET_1=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.11.0/24" \
  --availability-zone "${AWS_REGION}a" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-private-1a}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

PRIVATE_SUBNET_2=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.12.0/24" \
  --availability-zone "${AWS_REGION}b" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-private-1b}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

echo "✅ Subnets privadas: $PRIVATE_SUBNET_1, $PRIVATE_SUBNET_2"

# Crear Subnets de Base de Datos
echo "Creando subnets de base de datos..."
DB_SUBNET_1=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.21.0/24" \
  --availability-zone "${AWS_REGION}a" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-db-1a}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

DB_SUBNET_2=$(aws ec2 create-subnet \
  --vpc-id $VPC_ID \
  --cidr-block "10.0.22.0/24" \
  --availability-zone "${AWS_REGION}b" \
  --tag-specifications "ResourceType=subnet,Tags=[{Key=Name,Value=$PROJECT-db-1b}]" \
  --region $AWS_REGION \
  --query 'Subnet.SubnetId' \
  --output text)

echo "✅ Subnets de BD: $DB_SUBNET_1, $DB_SUBNET_2"

# Crear Route Table Pública
echo "Creando route table pública..."
PUBLIC_RT=$(aws ec2 create-route-table \
  --vpc-id $VPC_ID \
  --tag-specifications "ResourceType=route-table,Tags=[{Key=Name,Value=$PROJECT-public-rt}]" \
  --region $AWS_REGION \
  --query 'RouteTable.RouteTableId' \
  --output text)

aws ec2 create-route \
  --route-table-id $PUBLIC_RT \
  --destination-cidr-block "0.0.0.0/0" \
  --gateway-id $IGW_ID \
  --region $AWS_REGION

# Asociar subnets públicas a route table
aws ec2 associate-route-table \
  --subnet-id $PUBLIC_SUBNET_1 \
  --route-table-id $PUBLIC_RT \
  --region $AWS_REGION

aws ec2 associate-route-table \
  --subnet-id $PUBLIC_SUBNET_2 \
  --route-table-id $PUBLIC_RT \
  --region $AWS_REGION

echo "✅ Route table pública configurada"

# Guardar IDs en archivo
cat > .aws-resources.env << EOF
VPC_ID=$VPC_ID
IGW_ID=$IGW_ID
PUBLIC_SUBNET_1=$PUBLIC_SUBNET_1
PUBLIC_SUBNET_2=$PUBLIC_SUBNET_2
PRIVATE_SUBNET_1=$PRIVATE_SUBNET_1
PRIVATE_SUBNET_2=$PRIVATE_SUBNET_2
DB_SUBNET_1=$DB_SUBNET_1
DB_SUBNET_2=$DB_SUBNET_2
PUBLIC_RT=$PUBLIC_RT
AWS_REGION=$AWS_REGION
EOF

echo "✅ Archivo .aws-resources.env creado"
```

**Uso**:
```bash
bash scripts/01-setup-vpc.sh
source .aws-resources.env
```

---

## 🚀 Script 2: Crear RDS PostgreSQL

**Archivo**: `scripts/02-setup-rds.sh`

```bash
#!/bin/bash

set -e

source .aws-resources.env

PROJECT="vidasalud"
AWS_REGION=${AWS_REGION:-us-west-2}

# Variables de BD
DB_INSTANCE_ID="$PROJECT-db"
DB_USERNAME="vidasalud_prod"
DB_PASSWORD=$(openssl rand -base64 32)
DB_NAME="vidasalud"

echo "Creando Security Group para RDS..."
RDS_SG=$(aws ec2 create-security-group \
  --group-name "$PROJECT-rds-sg" \
  --description "Security group for RDS PostgreSQL" \
  --vpc-id $VPC_ID \
  --region $AWS_REGION \
  --query 'GroupId' \
  --output text)

# Permitir acceso desde BFF (puerto 5432)
aws ec2 authorize-security-group-ingress \
  --group-id $RDS_SG \
  --protocol tcp \
  --port 5432 \
  --cidr 10.0.0.0/8 \
  --region $AWS_REGION

echo "✅ Security Group RDS: $RDS_SG"

# Crear DB Subnet Group
echo "Creando DB Subnet Group..."
DB_SUBNET_GROUP="$PROJECT-db-subnet-group"

aws rds create-db-subnet-group \
  --db-subnet-group-name $DB_SUBNET_GROUP \
  --db-subnet-group-description "Subnet group for VidaSalud RDS" \
  --subnet-ids $DB_SUBNET_1 $DB_SUBNET_2 \
  --region $AWS_REGION || true

echo "✅ DB Subnet Group: $DB_SUBNET_GROUP"

# Crear instancia RDS
echo "Creando instancia RDS PostgreSQL..."
aws rds create-db-instance \
  --db-instance-identifier $DB_INSTANCE_ID \
  --db-instance-class db.t3.small \
  --engine postgres \
  --engine-version "16.1" \
  --master-username $DB_USERNAME \
  --master-user-password "$DB_PASSWORD" \
  --allocated-storage 20 \
  --storage-type gp3 \
  --db-name $DB_NAME \
  --vpc-security-group-ids $RDS_SG \
  --db-subnet-group-name $DB_SUBNET_GROUP \
  --multi-az \
  --backup-retention-period 7 \
  --storage-encrypted \
  --enable-cloudwatch-logs-exports postgresql \
  --region $AWS_REGION

echo "⏳ RDS creada (esto puede tomar 5-10 minutos)..."
aws rds wait db-instance-available \
  --db-instance-identifier $DB_INSTANCE_ID \
  --region $AWS_REGION

# Obtener endpoint
RDS_ENDPOINT=$(aws rds describe-db-instances \
  --db-instance-identifier $DB_INSTANCE_ID \
  --region $AWS_REGION \
  --query 'DBInstances[0].Endpoint.Address' \
  --output text)

echo "✅ RDS disponible: $RDS_ENDPOINT"

# Guardar credenciales en Secrets Manager
echo "Guardando credenciales en AWS Secrets Manager..."
aws secretsmanager create-secret \
  --name "$PROJECT/rds/prod" \
  --description "RDS credentials for VidaSalud production" \
  --secret-string "{
    \"username\": \"$DB_USERNAME\",
    \"password\": \"$DB_PASSWORD\",
    \"engine\": \"postgres\",
    \"host\": \"$RDS_ENDPOINT\",
    \"port\": 5432,
    \"dbname\": \"$DB_NAME\"
  }" \
  --region $AWS_REGION || true

echo "✅ Secreto guardado: $PROJECT/rds/prod"

# Actualizar archivo de recursos
echo "RDS_ENDPOINT=$RDS_ENDPOINT" >> .aws-resources.env
echo "RDS_SG=$RDS_SG" >> .aws-resources.env
echo "DB_USERNAME=$DB_USERNAME" >> .aws-resources.env
echo "DB_PASSWORD=$DB_PASSWORD" >> .aws-resources.env
```

**Uso**:
```bash
bash scripts/02-setup-rds.sh
```

---

## 🚀 Script 3: Crear AWS MQ (RabbitMQ)

**Archivo**: `scripts/03-setup-mq.sh`

```bash
#!/bin/bash

set -e

source .aws-resources.env

PROJECT="vidasalud"
MQ_BROKER_NAME="$PROJECT-mq"
MQ_USERNAME="vidasalud_amqp"
MQ_PASSWORD=$(openssl rand -base64 32)

echo "Creando Security Group para MQ..."
MQ_SG=$(aws ec2 create-security-group \
  --group-name "$PROJECT-mq-sg" \
  --description "Security group for AWS MQ RabbitMQ" \
  --vpc-id $VPC_ID \
  --region $AWS_REGION \
  --query 'GroupId' \
  --output text)

# Permitir AMQP (5672) desde BFF
aws ec2 authorize-security-group-ingress \
  --group-id $MQ_SG \
  --protocol tcp \
  --port 5672 \
  --cidr 10.0.0.0/8 \
  --region $AWS_REGION

echo "✅ Security Group MQ: $MQ_SG"

# Crear AWS MQ Broker
echo "Creando AWS MQ Broker (RabbitMQ)..."
aws mq create-broker \
  --broker-name $MQ_BROKER_NAME \
  --engine-type RABBITMQ \
  --engine-version "3.13.6" \
  --host-instance-type mq.t3.micro \
  --users UserName=$MQ_USERNAME,Password=$MQ_PASSWORD \
  --subnet-ids $PRIVATE_SUBNET_1 $PRIVATE_SUBNET_2 \
  --security-groups $MQ_SG \
  --deployment-mode SINGLE_INSTANCE_BROKER \
  --region $AWS_REGION

echo "⏳ MQ Broker creado (esto puede tomar 10-15 minutos)..."
# Esperar a que esté disponible
sleep 30

# Obtener detalles del broker
BROKER_ID=$(aws mq list-brokers --region $AWS_REGION --query 'BrokerSummaries[?BrokerName==`'$MQ_BROKER_NAME'`].BrokerId' --output text)
MQ_ENDPOINT=$(aws mq describe-broker --broker-id $BROKER_ID --region $AWS_REGION --query 'BrokerInstances[0].Endpoints.Amqp[0]' --output text)

echo "✅ MQ Broker disponible"
echo "   Endpoint AMQP: $MQ_ENDPOINT"
echo "   Username: $MQ_USERNAME"

# Guardar credenciales en Secrets Manager
echo "Guardando credenciales en AWS Secrets Manager..."
aws secretsmanager create-secret \
  --name "$PROJECT/mq/prod" \
  --description "MQ credentials for VidaSalud" \
  --secret-string "{
    \"username\": \"$MQ_USERNAME\",
    \"password\": \"$MQ_PASSWORD\",
    \"host\": \"$MQ_ENDPOINT\",
    \"port\": 5672
  }" \
  --region $AWS_REGION || true

echo "✅ Secreto guardado: $PROJECT/mq/prod"

# Actualizar archivo de recursos
echo "MQ_SG=$MQ_SG" >> .aws-resources.env
echo "MQ_BROKER_ID=$BROKER_ID" >> .aws-resources.env
echo "MQ_ENDPOINT=$MQ_ENDPOINT" >> .aws-resources.env
echo "MQ_USERNAME=$MQ_USERNAME" >> .aws-resources.env
echo "MQ_PASSWORD=$MQ_PASSWORD" >> .aws-resources.env
```

**Uso**:
```bash
bash scripts/03-setup-mq.sh
```

---

## 🚀 Script 4: Crear ECR Repository

**Archivo**: `scripts/04-setup-ecr.sh`

```bash
#!/bin/bash

set -e

source .aws-resources.env

PROJECT="vidasalud"
AWS_REGION=${AWS_REGION:-us-west-2}

# Crear repositorio ECR para Frontend
echo "Creando repositorio ECR para Frontend..."
aws ecr create-repository \
  --repository-name "$PROJECT/frontend" \
  --region $AWS_REGION || true

# Crear repositorio ECR para BFF
echo "Creando repositorio ECR para BFF..."
aws ecr create-repository \
  --repository-name "$PROJECT/bff" \
  --region $AWS_REGION || true

# Obtener cuenta de ECR
ECR_REGISTRY="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"

echo "✅ Repositorios ECR creados"
echo "   Frontend: $ECR_REGISTRY/$PROJECT/frontend"
echo "   BFF: $ECR_REGISTRY/$PROJECT/bff"

# Actualizar archivo de recursos
echo "ECR_REGISTRY=$ECR_REGISTRY" >> .aws-resources.env
```

**Uso**:
```bash
bash scripts/04-setup-ecr.sh
```

---

## 🚀 Script 5: Crear IAM Roles

**Archivo**: `scripts/05-setup-iam.sh`

```bash
#!/bin/bash

set -e

PROJECT="vidasalud"

echo "Creando IAM Role para EC2 (Frontend y BFF)..."

# Crear policy document
cat > /tmp/ec2-trust-policy.json << 'EOF'
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Principal": {
        "Service": "ec2.amazonaws.com"
      },
      "Action": "sts:AssumeRole"
    }
  ]
}
EOF

# Crear IAM Role
aws iam create-role \
  --role-name "$PROJECT-ec2-role" \
  --assume-role-policy-document file:///tmp/ec2-trust-policy.json || true

echo "✅ IAM Role creado: $PROJECT-ec2-role"

# Adjuntar políticas
echo "Adjuntando políticas..."

aws iam attach-role-policy \
  --role-name "$PROJECT-ec2-role" \
  --policy-arn "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"

aws iam attach-role-policy \
  --role-name "$PROJECT-ec2-role" \
  --policy-arn "arn:aws:iam::aws:policy/CloudWatchAgentServerPolicy"

# Crear policy custom para Secrets Manager y ECR
cat > /tmp/vidasalud-ec2-policy.json << 'EOF'
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "secretsmanager:GetSecretValue"
      ],
      "Resource": "arn:aws:secretsmanager:*:*:secret:vidasalud/*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "ecr:GetAuthorizationToken",
        "ecr:DescribeRepositories",
        "ecr:GetDownloadUrlForLayer",
        "ecr:BatchGetImage"
      ],
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "logs:CreateLogGroup",
        "logs:CreateLogStream",
        "logs:PutLogEvents"
      ],
      "Resource": "arn:aws:logs:*:*:log-group:/aws/vidasalud/*"
    }
  ]
}
EOF

aws iam put-role-policy \
  --role-name "$PROJECT-ec2-role" \
  --policy-name "$PROJECT-ec2-policy" \
  --policy-document file:///tmp/vidasalud-ec2-policy.json

echo "✅ Políticas adjuntadas"

# Crear Instance Profile
aws iam create-instance-profile \
  --instance-profile-name "$PROJECT-ec2-profile" || true

aws iam add-role-to-instance-profile \
  --instance-profile-name "$PROJECT-ec2-profile" \
  --role-name "$PROJECT-ec2-role" || true

echo "✅ Instance Profile creado: $PROJECT-ec2-profile"

rm -f /tmp/ec2-trust-policy.json /tmp/vidasalud-ec2-policy.json
```

**Uso**:
```bash
bash scripts/05-setup-iam.sh
```

---

## 🚀 Script 6: Crear ALB

**Archivo**: `scripts/06-setup-alb.sh`

```bash
#!/bin/bash

set -e

source .aws-resources.env

PROJECT="vidasalud"

echo "Creando Security Group para ALB..."
ALB_SG=$(aws ec2 create-security-group \
  --group-name "$PROJECT-alb-sg" \
  --description "Security group for ALB" \
  --vpc-id $VPC_ID \
  --region $AWS_REGION \
  --query 'GroupId' \
  --output text)

# Permitir HTTP y HTTPS
aws ec2 authorize-security-group-ingress \
  --group-id $ALB_SG \
  --protocol tcp \
  --port 80 \
  --cidr 0.0.0.0/0 \
  --region $AWS_REGION

aws ec2 authorize-security-group-ingress \
  --group-id $ALB_SG \
  --protocol tcp \
  --port 443 \
  --cidr 0.0.0.0/0 \
  --region $AWS_REGION

echo "✅ Security Group ALB: $ALB_SG"

# Crear ALB
echo "Creando Application Load Balancer..."
ALB_ARN=$(aws elbv2 create-load-balancer \
  --name "$PROJECT-alb" \
  --subnets $PUBLIC_SUBNET_1 $PUBLIC_SUBNET_2 \
  --security-groups $ALB_SG \
  --region $AWS_REGION \
  --query 'LoadBalancers[0].LoadBalancerArn' \
  --output text)

ALB_DNS=$(aws elbv2 describe-load-balancers \
  --load-balancer-arns $ALB_ARN \
  --region $AWS_REGION \
  --query 'LoadBalancers[0].DNSName' \
  --output text)

echo "✅ ALB creado: $ALB_DNS"

# Crear Target Group para Frontend
echo "Creando Target Group..."
TG_ARN=$(aws elbv2 create-target-group \
  --name "$PROJECT-frontend-tg" \
  --protocol HTTP \
  --port 80 \
  --vpc-id $VPC_ID \
  --region $AWS_REGION \
  --query 'TargetGroups[0].TargetGroupArn' \
  --output text)

# Configurar health check
aws elbv2 modify-target-group \
  --target-group-arn $TG_ARN \
  --health-check-path "/index.html" \
  --health-check-interval-seconds 30 \
  --health-check-timeout-seconds 10 \
  --healthy-threshold-count 2 \
  --unhealthy-threshold-count 3 \
  --region $AWS_REGION

echo "✅ Target Group creado"

# Crear listener
aws elbv2 create-listener \
  --load-balancer-arn $ALB_ARN \
  --protocol HTTP \
  --port 80 \
  --default-actions Type=forward,TargetGroupArn=$TG_ARN \
  --region $AWS_REGION

echo "✅ Listener creado"

# Guardar datos
echo "ALB_SG=$ALB_SG" >> .aws-resources.env
echo "ALB_ARN=$ALB_ARN" >> .aws-resources.env
echo "ALB_DNS=$ALB_DNS" >> .aws-resources.env
echo "TG_ARN=$TG_ARN" >> .aws-resources.env
```

**Uso**:
```bash
bash scripts/06-setup-alb.sh
source .aws-resources.env
```

---

## 🚀 Script 7: Crear EC2 Instances

**Archivo**: `scripts/07-setup-ec2.sh`

```bash
#!/bin/bash

set -e

source .aws-resources.env

PROJECT="vidasalud"
INSTANCE_TYPE="t3.small"  # Frontend
KEY_NAME="vidasalud-key"  # Crear esto en EC2 Dashboard

# Crear key pair si no existe
aws ec2 create-key-pair \
  --key-name $KEY_NAME \
  --region $AWS_REGION \
  --query 'KeyMaterial' \
  --output text > ${KEY_NAME}.pem
chmod 400 ${KEY_NAME}.pem

echo "✅ Key pair creado: ${KEY_NAME}.pem"

# User data script para frontend
cat > /tmp/frontend-userdata.sh << 'EOF'
#!/bin/bash
yum update -y
yum install -y docker git

systemctl start docker
systemctl enable docker

# Clonar repositorio
cd /opt
git clone https://github.com/tu-repo/Cloud-Native-I.git
cd Cloud-Native-I/frontend

# Crear .env desde variables
cat > .env << ENV_EOF
VITE_AZURE_CLIENT_ID=${VITE_AZURE_CLIENT_ID}
VITE_AZURE_TENANT_ID=${VITE_AZURE_TENANT_ID}
VITE_API_SCOPE=${VITE_API_SCOPE}
VITE_API_GATEWAY_URL=${VITE_API_GATEWAY_URL}
ENV_EOF

# Build Docker
docker build -t vidasalud-frontend:latest .

# Ejecutar container
docker run -d --name vidasalud-frontend \
  -p 80:80 \
  --restart unless-stopped \
  vidasalud-frontend:latest
EOF

# Crear instancia EC2 Frontend
echo "Creando instancia EC2 Frontend..."

FRONTEND_INSTANCE_1=$(aws ec2 run-instances \
  --image-id ami-0c94855ba95c574c8 \  # Amazon Linux 2 en us-west-2
  --instance-type t3.small \
  --key-name $KEY_NAME \
  --security-group-ids $(aws ec2 create-security-group \
    --group-name "$PROJECT-frontend-sg" \
    --description "Frontend SG" \
    --vpc-id $VPC_ID \
    --region $AWS_REGION \
    --query 'GroupId' \
    --output text) \
  --subnet-id $PRIVATE_SUBNET_1 \
  --iam-instance-profile Name=$PROJECT-ec2-profile \
  --region $AWS_REGION \
  --query 'Instances[0].InstanceId' \
  --output text)

echo "✅ Instancia Frontend 1: $FRONTEND_INSTANCE_1"

# Registrar en Target Group
aws elbv2 register-targets \
  --target-group-arn $TG_ARN \
  --targets Id=$FRONTEND_INSTANCE_1 \
  --region $AWS_REGION

echo "✅ Instancia registrada en Target Group"

# Guardar datos
echo "FRONTEND_INSTANCE_1=$FRONTEND_INSTANCE_1" >> .aws-resources.env
```

**Uso**:
```bash
bash scripts/07-setup-ec2.sh
```

---

## 📝 Resumen de Despliegue Completo

Ejecuta en orden:

```bash
# 1. VPC y Networking
bash scripts/01-setup-vpc.sh
source .aws-resources.env

# 2. Base de datos
bash scripts/02-setup-rds.sh

# 3. Message Broker
bash scripts/03-setup-mq.sh

# 4. Container Registry
bash scripts/04-setup-ecr.sh

# 5. IAM Roles
bash scripts/05-setup-iam.sh

# 6. Load Balancer
bash scripts/06-setup-alb.sh

# 7. EC2 Instances
bash scripts/07-setup-ec2.sh

# 8. Verificar
source .aws-resources.env
echo "VPC: $VPC_ID"
echo "ALB: $ALB_DNS"
echo "RDS: $RDS_ENDPOINT"
echo "MQ: $MQ_ENDPOINT"
```

---

## ✅ Verificaciones Post-Despliegue

```bash
# 1. Verificar VPC
aws ec2 describe-vpcs --vpc-ids $VPC_ID --region $AWS_REGION

# 2. Verificar RDS
aws rds describe-db-instances --db-instance-identifier $PROJECT-db --region $AWS_REGION

# 3. Verificar MQ
aws mq describe-broker --broker-id $MQ_BROKER_ID --region $AWS_REGION

# 4. Verificar ALB
aws elbv2 describe-load-balancers --load-balancer-arns $ALB_ARN --region $AWS_REGION

# 5. Verificar EC2
aws ec2 describe-instances --instance-ids $FRONTEND_INSTANCE_1 --region $AWS_REGION

# 6. Acceder a Frontend
curl http://$ALB_DNS
```

---

## 🧹 Limpieza (Eliminar Todos los Recursos)

**ADVERTENCIA**: Esto es irreversible.

```bash
bash scripts/99-cleanup.sh
```

---

Fin de los scripts de recuperación.
