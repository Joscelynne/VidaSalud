aws_region   = "us-east-1"
project_name = "vidasalud"
environment  = "prod"

# VPC
vpc_cidr = "10.0.0.0/16"

# EC2
ec2_ami_id              = "ami-014035e58e83d7505"
ec2_key_name            = "vockey"
lab_instance_profile    = "LabInstanceProfile"
messaging_instance_type = "t3.medium"
bff_instance_type       = "t3.small"
frontend_instance_type  = "t3.micro"

# RDS
rds_instance_class    = "db.t3.small"
rds_storage_gb        = 50
rds_storage_type      = "gp3"
rds_storage_encrypted = true
rds_multi_az          = true
backup_retention_days = 7
db_username           = "vidasalud"

# Monitoring
log_retention_days = 30
