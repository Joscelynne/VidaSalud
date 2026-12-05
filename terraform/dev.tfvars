aws_region   = "us-east-1"
project_name = "vidasalud"
environment  = "dev"

# VPC
vpc_cidr = "10.0.0.0/16"

# EC2 (AWS Academy LabInstanceProfile)
ec2_ami_id              = "ami-014035e58e83d7505"
ec2_key_name            = "vockey"
lab_instance_profile    = "LabInstanceProfile"
messaging_instance_type = "t3.medium"
bff_instance_type       = "t3.small"
frontend_instance_type  = "t3.micro"

# RDS
rds_instance_class    = "db.t3.micro"
rds_storage_gb        = 20
rds_storage_type      = "gp2"
rds_storage_encrypted = false
rds_multi_az          = false
backup_retention_days = 1
db_username           = "vidasalud"

# Monitoring
log_retention_days = 7
