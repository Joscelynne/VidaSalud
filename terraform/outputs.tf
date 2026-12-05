output "vpc_id" {
  description = "VPC ID"
  value       = aws_vpc.main.id
}

output "vpc_cidr" {
  description = "VPC CIDR block"
  value       = aws_vpc.main.cidr_block
}

output "public_subnet_ids" {
  description = "Public subnet IDs"
  value       = aws_subnet.public[*].id
}

output "private_subnet_ids" {
  description = "Private subnet IDs"
  value       = aws_subnet.private[*].id
}

output "database_subnet_ids" {
  description = "Database subnet IDs"
  value       = aws_subnet.database[*].id
}

output "api_gateway_url" {
  description = "Public HTTPS API Gateway URL (Frontend + BFF)"
  value       = aws_apigatewayv2_api.main.api_endpoint
}

output "alb_dns_name" {
  description = "ALB DNS name"
  value       = aws_lb.main.dns_name
}

output "alb_arn" {
  description = "ALB ARN"
  value       = aws_lb.main.arn
}

output "frontend_target_group_arn" {
  description = "Frontend Target Group ARN"
  value       = aws_lb_target_group.frontend.arn
}

output "bff_target_group_arn" {
  description = "BFF Target Group ARN"
  value       = aws_lb_target_group.bff.arn
}

output "ec2_instance_ids" {
  description = "Running EC2 instance IDs"
  value = {
    messaging = aws_instance.messaging.id
    bff       = aws_instance.bff.id
    frontend  = aws_instance.frontend.id
  }
}

output "ec2_private_ips" {
  description = "Running EC2 private IPs"
  value = {
    messaging = aws_instance.messaging.private_ip
    bff       = aws_instance.bff.private_ip
    frontend  = aws_instance.frontend.private_ip
  }
}

output "rds_endpoint" {
  description = "RDS endpoint"
  value       = aws_db_instance.main.endpoint
}

output "rds_address" {
  description = "RDS address (hostname only)"
  value       = aws_db_instance.main.address
}

output "frontend_ecr_repository_url" {
  description = "Frontend ECR repository URL"
  value       = aws_ecr_repository.frontend.repository_url
}

output "bff_ecr_repository_url" {
  description = "BFF ECR repository URL"
  value       = aws_ecr_repository.bff.repository_url
}

output "cloudwatch_log_groups" {
  description = "CloudWatch Log Groups"
  value = [
    aws_cloudwatch_log_group.frontend.name,
    aws_cloudwatch_log_group.bff.name,
    aws_cloudwatch_log_group.messaging.name
  ]
}

output "rds_secret_arn" {
  description = "RDS credentials secret ARN"
  value       = aws_secretsmanager_secret.rds_credentials.arn
  sensitive   = true
}

output "messaging_secret_arn" {
  description = "Messaging credentials secret ARN"
  value       = aws_secretsmanager_secret.messaging_credentials.arn
  sensitive   = true
}

output "infrastructure_summary" {
  description = "Summary of deployed infrastructure"
  value = {
    region          = var.aws_region
    project         = var.project_name
    environment     = var.environment
    vpc_id          = aws_vpc.main.id
    api_gateway_url = aws_apigatewayv2_api.main.api_endpoint
    alb_dns         = aws_lb.main.dns_name
    rds_endpoint    = aws_db_instance.main.address
    messaging_ip    = aws_instance.messaging.private_ip
    bff_ip          = aws_instance.bff.private_ip
    frontend_ip     = aws_instance.frontend.private_ip
    frontend_ecr    = aws_ecr_repository.frontend.repository_url
    bff_ecr         = aws_ecr_repository.bff.repository_url
  }
}
