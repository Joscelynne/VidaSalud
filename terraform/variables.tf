variable "aws_region" {
  description = "AWS region"
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Project name (used for naming resources)"
  type        = string
  default     = "vidasalud"
}

variable "environment" {
  description = "Environment (dev, staging, prod)"
  type        = string
  default     = "dev"

  validation {
    condition     = contains(["dev", "staging", "prod"], var.environment)
    error_message = "Environment must be dev, staging, or prod."
  }
}

# ==================================================
# VPC CONFIGURATION
# ==================================================

variable "vpc_cidr" {
  description = "CIDR block for VPC"
  type        = string
  default     = "10.0.0.0/16"
}

variable "public_subnets" {
  description = "Public subnet CIDR blocks"
  type        = list(string)
  default     = ["10.0.1.0/24", "10.0.2.0/24"]
}

variable "private_subnets" {
  description = "Private subnet CIDR blocks"
  type        = list(string)
  default     = ["10.0.11.0/24", "10.0.12.0/24"]
}

variable "database_subnets" {
  description = "Database subnet CIDR blocks"
  type        = list(string)
  default     = ["10.0.21.0/24", "10.0.22.0/24"]
}

# ==================================================
# EC2 COMPUTE & MESSAGING CONFIGURATION
# ==================================================

variable "ec2_ami_id" {
  description = "Ubuntu 24.04 LTS AMI ID"
  type        = string
  default     = "ami-014035e58e83d7505"
}

variable "ec2_key_name" {
  description = "EC2 SSH key pair name"
  type        = string
  default     = "vockey"
}

variable "lab_instance_profile" {
  description = "IAM Instance Profile name (AWS Academy LabInstanceProfile)"
  type        = string
  default     = "LabInstanceProfile"
}

variable "messaging_instance_type" {
  description = "Instance type for RabbitMQ + Kafka + ZooKeeper host"
  type        = string
  default     = "t3.medium"
}

variable "bff_instance_type" {
  description = "Instance type for Spring Boot BFF host"
  type        = string
  default     = "t3.small"
}

variable "frontend_instance_type" {
  description = "Instance type for React + Nginx Frontend host"
  type        = string
  default     = "t3.micro"
}

# ==================================================
# RDS CONFIGURATION
# ==================================================

variable "rds_instance_class" {
  description = "RDS instance class"
  type        = string
  default     = "db.t3.micro"
}

variable "rds_storage_gb" {
  description = "RDS storage in GB"
  type        = number
  default     = 20
}

variable "rds_storage_type" {
  description = "RDS storage type"
  type        = string
  default     = "gp2"
}

variable "rds_storage_encrypted" {
  description = "Encrypt RDS storage"
  type        = bool
  default     = false
}

variable "rds_multi_az" {
  description = "Enable Multi-AZ deployment"
  type        = bool
  default     = false
}

variable "backup_retention_days" {
  description = "RDS backup retention period in days"
  type        = number
  default     = 1
}

variable "db_name" {
  description = "Initial database name"
  type        = string
  default     = "vidasalud"
}

variable "db_username" {
  description = "Database master username"
  type        = string
  default     = "vidasalud"
  sensitive   = true
}

variable "db_password" {
  description = "Database master password (provide via TF_VAR_db_password)"
  type        = string
  sensitive   = true
}

# ==================================================
# MONITORING
# ==================================================

variable "log_retention_days" {
  description = "CloudWatch log retention period"
  type        = number
  default     = 7
}

# ==================================================
# AUTH / API GATEWAY JWT & CORS CONFIGURATION
# ==================================================

variable "azure_tenant_id" {
  description = "Microsoft Entra ID (Azure AD) Tenant ID for API Gateway JWT Authorizer"
  type        = string
  default     = "877a72d5-ba5e-45e0-8b5c-ebb0268f993a"
}

variable "azure_api_client_id" {
  description = "Microsoft Entra ID Application (Client) ID for API audience validation"
  type        = string
  default     = "693636ac-8558-4324-851a-974c8dce1005"
}

variable "cors_allowed_origins" {
  description = "Allowed CORS origins for API Gateway"
  type        = list(string)
  default     = ["https://1pn76wesfd.execute-api.us-east-1.amazonaws.com", "http://localhost:5173"]
}
