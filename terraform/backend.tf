# Backend remoto en S3 (descomentar cuando esté listo para usar)
# terraform {
#   backend "s3" {
#     bucket         = "vidasalud-terraform-state"
#     key            = "prod/terraform.tfstate"
#     region         = "us-west-2"
#     encrypt        = true
#     dynamodb_table = "terraform-locks"
#   }
# }

# Para usar backend remoto:
# 1. Crear bucket S3: aws s3api create-bucket --bucket vidasalud-terraform-state --region us-west-2
# 2. Habilitar versionado: aws s3api put-bucket-versioning --bucket vidasalud-terraform-state --versioning-configuration Status=Enabled
# 3. Crear tabla DynamoDB para locks
# 4. Descomentar bloque backend
# 5. Ejecutar: terraform init -upgrade

# Versión local (comentada):
# terraform init
# terraform plan -var-file="dev.tfvars"
# terraform apply -var-file="dev.tfvars"
