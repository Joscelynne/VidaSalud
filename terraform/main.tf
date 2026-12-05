terraform {
  required_version = ">= 1.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

data "aws_availability_zones" "available" {
  state = "available"
}

# ==================================================
# VPC Y NETWORKING
# ==================================================

resource "aws_vpc" "main" {
  cidr_block           = var.vpc_cidr
  enable_dns_hostnames = true
  enable_dns_support   = true

  tags = {
    Name = "${var.project_name}-vpc"
  }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = {
    Name = "${var.project_name}-igw"
  }
}

# ==================================================
# SUBNETS PÚBLICAS (ALB + NAT)
# ==================================================

resource "aws_subnet" "public" {
  count                   = 2
  vpc_id                  = aws_vpc.main.id
  cidr_block              = var.public_subnets[count.index]
  availability_zone       = data.aws_availability_zones.available.names[count.index]
  map_public_ip_on_launch = true

  tags = {
    Name = "${var.project_name}-public-subnet-${count.index + 1}"
    Type = "Public"
  }
}

resource "aws_eip" "nat" {
  count  = 2
  domain = "vpc"

  depends_on = [aws_internet_gateway.main]

  tags = {
    Name = "${var.project_name}-eip-nat-${count.index + 1}"
  }
}

resource "aws_nat_gateway" "main" {
  count         = 2
  allocation_id = aws_eip.nat[count.index].id
  subnet_id     = aws_subnet.public[count.index].id

  depends_on = [aws_internet_gateway.main]

  tags = {
    Name = "${var.project_name}-nat-${count.index + 1}"
  }
}

# ==================================================
# SUBNETS PRIVADAS (EC2: Frontend, BFF, Messaging)
# ==================================================

resource "aws_subnet" "private" {
  count             = 2
  vpc_id            = aws_vpc.main.id
  cidr_block        = var.private_subnets[count.index]
  availability_zone = data.aws_availability_zones.available.names[count.index]

  tags = {
    Name = "${var.project_name}-private-subnet-${count.index + 1}"
    Type = "Private"
  }
}

# ==================================================
# SUBNETS DE BASE DE DATOS (RDS PostgreSQL)
# ==================================================

resource "aws_subnet" "database" {
  count             = 2
  vpc_id            = aws_vpc.main.id
  cidr_block        = var.database_subnets[count.index]
  availability_zone = data.aws_availability_zones.available.names[count.index]

  tags = {
    Name = "${var.project_name}-db-subnet-${count.index + 1}"
    Type = "Database"
  }
}

# ==================================================
# ROUTE TABLES Y RUTAS
# ==================================================

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }

  tags = {
    Name = "${var.project_name}-public-rt"
  }
}

resource "aws_route_table_association" "public" {
  count          = 2
  subnet_id      = aws_subnet.public[count.index].id
  route_table_id = aws_route_table.public.id
}

resource "aws_route_table" "private" {
  count  = 2
  vpc_id = aws_vpc.main.id

  route {
    cidr_block     = "0.0.0.0/0"
    nat_gateway_id = aws_nat_gateway.main[count.index].id
  }

  tags = {
    Name = "${var.project_name}-private-rt-${count.index + 1}"
  }
}

resource "aws_route_table_association" "private" {
  count          = 2
  subnet_id      = aws_subnet.private[count.index].id
  route_table_id = aws_route_table.private[count.index].id
}

resource "aws_route_table" "database" {
  vpc_id = aws_vpc.main.id

  tags = {
    Name = "${var.project_name}-db-rt"
  }
}

resource "aws_route_table_association" "database" {
  count          = 2
  subnet_id      = aws_subnet.database[count.index].id
  route_table_id = aws_route_table.database.id
}

# ==================================================
# SECURITY GROUPS (Hardened: sin SSH público 0.0.0.0/0)
# ==================================================

resource "aws_security_group" "alb" {
  name_prefix = "${var.project_name}-alb-"
  description = "Security group for ALB"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  ingress {
    from_port   = 443
    to_port     = 443
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.project_name}-alb-sg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_security_group" "frontend" {
  name_prefix = "${var.project_name}-frontend-"
  description = "Security group for Frontend EC2"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port       = 80
    to_port         = 80
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.project_name}-frontend-sg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_security_group" "bff" {
  name_prefix = "${var.project_name}-bff-"
  description = "Security group for BFF EC2"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port       = 8080
    to_port         = 8080
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.project_name}-bff-sg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_security_group" "rds" {
  name_prefix = "${var.project_name}-rds-"
  description = "Security group for RDS PostgreSQL"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port       = 5432
    to_port         = 5432
    protocol        = "tcp"
    security_groups = [aws_security_group.bff.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.project_name}-rds-sg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

# Security Group para EC2 de Mensajería (RabbitMQ AMQP + Apache Kafka)
resource "aws_security_group" "messaging" {
  name_prefix = "${var.project_name}-mq-"
  description = "Security group for AWS MQ RabbitMQ"
  vpc_id      = aws_vpc.main.id

  ingress {
    from_port       = 5672
    to_port         = 5672
    protocol        = "tcp"
    security_groups = [aws_security_group.bff.id]
  }

  ingress {
    from_port       = 9092
    to_port         = 9094
    protocol        = "tcp"
    security_groups = [aws_security_group.bff.id]
  }

  ingress {
    from_port       = 8090
    to_port         = 8090
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }

  ingress {
    from_port       = 15672
    to_port         = 15672
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.project_name}-mq-sg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

# ==================================================
# APPLICATION LOAD BALANCER & TARGET GROUPS
# ==================================================

resource "aws_lb" "main" {
  name               = "${var.project_name}-alb"
  internal           = false
  load_balancer_type = "application"
  security_groups    = [aws_security_group.alb.id]
  subnets            = aws_subnet.public[*].id

  enable_deletion_protection = false

  tags = {
    Name = "${var.project_name}-alb"
  }
}

resource "aws_lb_target_group" "frontend" {
  name_prefix = "fe-"
  port        = 80
  protocol    = "HTTP"
  vpc_id      = aws_vpc.main.id

  health_check {
    healthy_threshold   = 2
    unhealthy_threshold = 2
    timeout             = 5
    interval            = 30
    path                = "/index.html"
    matcher             = "200"
  }

  tags = {
    Name = "${var.project_name}-frontend-tg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_lb_target_group" "bff" {
  name_prefix = "bff-"
  port        = 8080
  protocol    = "HTTP"
  vpc_id      = aws_vpc.main.id

  health_check {
    healthy_threshold   = 2
    unhealthy_threshold = 2
    timeout             = 5
    interval            = 30
    path                = "/actuator/health"
    matcher             = "200"
  }

  tags = {
    Name = "${var.project_name}-bff-tg"
  }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.main.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.frontend.arn
  }
}

resource "aws_lb_listener_rule" "bff_api" {
  listener_arn = aws_lb_listener.http.arn
  priority     = 10

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.bff.arn
  }

  condition {
    path_pattern {
      values = ["/api/*", "/actuator/*"]
    }
  }
}

resource "aws_lb_target_group" "kafka_ui" {
  name     = "${var.project_name}-kafka-ui-tg"
  port     = 8090
  protocol = "HTTP"
  vpc_id   = aws_vpc.main.id

  health_check {
    healthy_threshold   = 2
    unhealthy_threshold = 2
    timeout             = 5
    interval            = 30
    path                = "/kafka-ui/"
    matcher             = "200-399"
  }
}

resource "aws_lb_target_group" "rabbitmq_ui" {
  name     = "${var.project_name}-rabbitmq-ui-tg"
  port     = 15672
  protocol = "HTTP"
  vpc_id   = aws_vpc.main.id

  health_check {
    healthy_threshold   = 2
    unhealthy_threshold = 2
    timeout             = 5
    interval            = 30
    path                = "/rabbitmq/"
    matcher             = "200-399"
  }
}

resource "aws_lb_listener_rule" "kafka_ui" {
  listener_arn = aws_lb_listener.http.arn
  priority     = 20

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.kafka_ui.arn
  }

  condition {
    path_pattern {
      values = ["/kafka-ui", "/kafka-ui/*"]
    }
  }
}

resource "aws_lb_listener_rule" "rabbitmq_ui" {
  listener_arn = aws_lb_listener.http.arn
  priority     = 30

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.rabbitmq_ui.arn
  }

  condition {
    path_pattern {
      values = ["/rabbitmq", "/rabbitmq/*"]
    }
  }
}

resource "aws_lb_target_group_attachment" "kafka_ui" {
  target_group_arn = aws_lb_target_group.kafka_ui.arn
  target_id        = aws_instance.messaging.id
  port             = 8090
}

resource "aws_lb_target_group_attachment" "rabbitmq_ui" {
  target_group_arn = aws_lb_target_group.rabbitmq_ui.arn
  target_id        = aws_instance.messaging.id
  port             = 15672
}

resource "aws_lb_target_group_attachment" "frontend" {
  target_group_arn = aws_lb_target_group.frontend.arn
  target_id        = aws_instance.frontend.id
  port             = 80
}

resource "aws_lb_target_group_attachment" "bff" {
  target_group_arn = aws_lb_target_group.bff.arn
  target_id        = aws_instance.bff.id
  port             = 8080
}

# ==================================================
# API GATEWAY HTTP API (HTTPS front-door hacia ALB)
# ==================================================

resource "aws_apigatewayv2_api" "main" {
  name          = "${var.project_name}-api"
  protocol_type = "HTTP"

  cors_configuration {
    allow_headers = ["Authorization", "Content-Type", "X-Requested-With", "X-Trace-Id"]
    allow_methods = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"]
    allow_origins = var.cors_allowed_origins
    max_age       = 3600
  }
}

resource "aws_apigatewayv2_authorizer" "entra_jwt" {
  api_id           = aws_apigatewayv2_api.main.id
  authorizer_type  = "JWT"
  identity_sources = ["$request.header.Authorization"]
  name             = "${var.project_name}-entra-jwt-authorizer"

  jwt_configuration {
    audience = [var.azure_api_client_id, "api://${var.azure_api_client_id}"]
    issuer   = "https://login.microsoftonline.com/${var.azure_tenant_id}/v2.0"
  }
}

resource "aws_apigatewayv2_integration" "root" {
  api_id                 = aws_apigatewayv2_api.main.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = "http://${aws_lb.main.dns_name}/"
  payload_format_version = "1.0"
  timeout_milliseconds   = 30000
}

resource "aws_apigatewayv2_integration" "proxy" {
  api_id                 = aws_apigatewayv2_api.main.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = "http://${aws_lb.main.dns_name}/{proxy}"
  payload_format_version = "1.0"
  timeout_milliseconds   = 30000
}

resource "aws_apigatewayv2_integration" "api_proxy" {
  api_id                 = aws_apigatewayv2_api.main.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  integration_uri        = "http://${aws_lb.main.dns_name}/{proxy}"
  payload_format_version = "1.0"
  timeout_milliseconds   = 30000

  request_parameters = {
    "overwrite:path" = "/api/$request.path.proxy"
  }
}

resource "aws_apigatewayv2_route" "root" {
  api_id    = aws_apigatewayv2_api.main.id
  route_key = "ANY /"
  target    = "integrations/${aws_apigatewayv2_integration.root.id}"
}

resource "aws_apigatewayv2_route" "api_protected" {
  for_each = toset(["GET", "POST", "PUT", "PATCH", "DELETE"])

  api_id             = aws_apigatewayv2_api.main.id
  route_key          = "${each.value} /api/{proxy+}"
  target             = "integrations/${aws_apigatewayv2_integration.api_proxy.id}"
  authorization_type = "JWT"
  authorizer_id      = aws_apigatewayv2_authorizer.entra_jwt.id
}

resource "aws_apigatewayv2_route" "api_options" {
  api_id    = aws_apigatewayv2_api.main.id
  route_key = "OPTIONS /api/{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.api_proxy.id}"
}

resource "aws_apigatewayv2_route" "proxy" {
  api_id    = aws_apigatewayv2_api.main.id
  route_key = "ANY /{proxy+}"
  target    = "integrations/${aws_apigatewayv2_integration.proxy.id}"
}

resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.main.id
  name        = "$default"
  auto_deploy = true
}

# ==================================================
# EC2 INSTANCES (Messaging, BFF, Frontend)
# ==================================================

resource "aws_instance" "messaging" {
  ami                    = var.ec2_ami_id
  instance_type          = var.messaging_instance_type
  subnet_id              = aws_subnet.private[0].id
  vpc_security_group_ids = [aws_security_group.messaging.id]
  iam_instance_profile   = var.lab_instance_profile
  key_name               = var.ec2_key_name

  root_block_device {
    volume_size = 20
    volume_type = "gp3"
  }

  tags = {
    Name    = "${var.project_name}-messaging"
    Project = "VidaSalud"
  }

  lifecycle {
    ignore_changes = [user_data, user_data_base64]
  }
}

resource "aws_instance" "bff" {
  ami                    = var.ec2_ami_id
  instance_type          = var.bff_instance_type
  subnet_id              = aws_subnet.private[0].id
  vpc_security_group_ids = [aws_security_group.bff.id]
  iam_instance_profile   = var.lab_instance_profile
  key_name               = var.ec2_key_name

  root_block_device {
    volume_size = 20
    volume_type = "gp3"
  }

  tags = {
    Name    = "${var.project_name}-bff"
    Project = "VidaSalud"
  }

  lifecycle {
    ignore_changes = [user_data, user_data_base64]
  }
}

resource "aws_instance" "frontend" {
  ami                    = var.ec2_ami_id
  instance_type          = var.frontend_instance_type
  subnet_id              = aws_subnet.private[1].id
  vpc_security_group_ids = [aws_security_group.frontend.id]
  iam_instance_profile   = var.lab_instance_profile
  key_name               = var.ec2_key_name

  root_block_device {
    volume_size = 15
    volume_type = "gp3"
  }

  tags = {
    Name    = "${var.project_name}-frontend"
    Project = "VidaSalud"
  }

  lifecycle {
    ignore_changes = [user_data, user_data_base64]
  }
}

# ==================================================
# RDS POSTGRESQL
# ==================================================

resource "aws_db_subnet_group" "main" {
  name       = "${var.project_name}-db-subnet-group"
  subnet_ids = aws_subnet.database[*].id

  tags = {
    Name = "${var.project_name}-db-subnet-group"
  }
}

resource "aws_db_instance" "main" {
  identifier     = "${var.project_name}-db"
  engine         = "postgres"
  engine_version = "16.13"
  instance_class = var.rds_instance_class

  allocated_storage       = var.rds_storage_gb
  storage_type            = var.rds_storage_type
  storage_encrypted       = var.rds_storage_encrypted
  db_name                 = var.db_name
  username                = var.db_username
  password                = var.db_password
  db_subnet_group_name    = aws_db_subnet_group.main.name
  vpc_security_group_ids  = [aws_security_group.rds.id]
  publicly_accessible     = false
  skip_final_snapshot     = true
  backup_retention_period = var.backup_retention_days
  backup_window           = "06:17-06:47"
  maintenance_window      = "wed:06:56-wed:07:26"
  multi_az                = var.rds_multi_az

  tags = {
    Name    = "${var.project_name}-db"
    Project = "VidaSalud"
  }

  lifecycle {
    ignore_changes = [password]
  }
}

# ==================================================
# ECR (ELASTIC CONTAINER REGISTRY)
# ==================================================

resource "aws_ecr_repository" "frontend" {
  name                 = "${var.project_name}/frontend"
  image_tag_mutability = "IMMUTABLE"
  force_delete         = var.environment != "prod"

  image_scanning_configuration {
    scan_on_push = true
  }

  tags = {
    Name = "${var.project_name}-frontend-ecr"
  }
}

resource "aws_ecr_repository" "bff" {
  name                 = "${var.project_name}/bff"
  image_tag_mutability = "IMMUTABLE"
  force_delete         = var.environment != "prod"

  image_scanning_configuration {
    scan_on_push = true
  }

  tags = {
    Name = "${var.project_name}-bff-ecr"
  }
}

resource "aws_ecr_lifecycle_policy" "cleanup" {
  for_each = {
    frontend = "${var.project_name}/frontend"
    bff      = "${var.project_name}/bff"
  }
  repository = each.value

  depends_on = [aws_ecr_repository.frontend, aws_ecr_repository.bff]

  policy = jsonencode({
    rules = [
      {
        rulePriority = 1
        description  = "Expire untagged images after 1 day"
        selection = {
          tagStatus   = "untagged"
          countType   = "sinceImagePushed"
          countUnit   = "days"
          countNumber = 1
        }
        action = {
          type = "expire"
        }
      },
      {
        rulePriority = 2
        description  = "Keep last 10 tagged images"
        selection = {
          tagStatus     = "tagged"
          tagPrefixList = ["v", "latest"]
          countType     = "imageCountMoreThan"
          countNumber   = 10
        }
        action = {
          type = "expire"
        }
      }
    ]
  })
}

# ==================================================
# CLOUDWATCH LOGS & ALARMS
# ==================================================

resource "aws_cloudwatch_log_group" "frontend" {
  name              = "/aws/${var.project_name}/frontend"
  retention_in_days = var.log_retention_days

  tags = {
    Name = "${var.project_name}-frontend-logs"
  }
}

resource "aws_cloudwatch_log_group" "bff" {
  name              = "/aws/${var.project_name}/bff"
  retention_in_days = var.log_retention_days

  tags = {
    Name = "${var.project_name}-bff-logs"
  }
}

resource "aws_cloudwatch_log_group" "messaging" {
  name              = "/aws/${var.project_name}/messaging"
  retention_in_days = var.log_retention_days

  tags = {
    Name = "${var.project_name}-messaging-logs"
  }
}

resource "aws_cloudwatch_metric_alarm" "bff_unhealthy" {
  alarm_name          = "${var.project_name}-bff-unhealthy-targets"
  alarm_description   = "Alert when BFF target group has unhealthy hosts"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "UnHealthyHostCount"
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 2
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "breaching"

  dimensions = {
    TargetGroup  = aws_lb_target_group.bff.arn_suffix
    LoadBalancer = aws_lb.main.arn_suffix
  }
}

resource "aws_cloudwatch_metric_alarm" "frontend_unhealthy" {
  alarm_name          = "${var.project_name}-frontend-unhealthy-targets"
  alarm_description   = "Alert when Frontend target group has unhealthy hosts"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "UnHealthyHostCount"
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 2
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "breaching"

  dimensions = {
    TargetGroup  = aws_lb_target_group.frontend.arn_suffix
    LoadBalancer = aws_lb.main.arn_suffix
  }
}

resource "aws_cloudwatch_metric_alarm" "rds_high_cpu" {
  alarm_name          = "${var.project_name}-rds-high-cpu"
  alarm_description   = "Alert when RDS PostgreSQL CPU exceeds 80%"
  namespace           = "AWS/RDS"
  metric_name         = "CPUUtilization"
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 2
  threshold           = 80
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"

  dimensions = {
    DBInstanceIdentifier = aws_db_instance.main.identifier
  }
}

resource "aws_cloudwatch_metric_alarm" "bff_high_cpu" {
  alarm_name          = "${var.project_name}-bff-high-cpu"
  alarm_description   = "Alert when BFF EC2 CPU exceeds 80%"
  namespace           = "AWS/EC2"
  metric_name         = "CPUUtilization"
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 2
  threshold           = 80
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"

  dimensions = {
    InstanceId = aws_instance.bff.id
  }
}

# ==================================================
# SECRETS MANAGER
# ==================================================

resource "aws_secretsmanager_secret" "rds_credentials" {
  name                    = "${var.project_name}/rds/prod"
  description             = "RDS PostgreSQL credentials for VidaSalud"
  recovery_window_in_days = 7

  tags = {
    Project = var.project_name
  }
}

resource "aws_secretsmanager_secret_version" "rds_credentials" {
  secret_id = aws_secretsmanager_secret.rds_credentials.id
  secret_string = jsonencode({
    username = var.db_username
    password = var.db_password
    engine   = "postgres"
    host     = aws_db_instance.main.address
    port     = 5432
    dbname   = var.db_name
  })

  lifecycle {
    ignore_changes = [secret_string]
  }
}

resource "aws_secretsmanager_secret" "messaging_credentials" {
  name                    = "${var.project_name}/messaging/prod"
  description             = "RabbitMQ and Kafka messaging endpoints/credentials for VidaSalud"
  recovery_window_in_days = 7

  tags = {
    Project = var.project_name
  }
}

resource "aws_secretsmanager_secret_version" "messaging_credentials" {
  secret_id = aws_secretsmanager_secret.messaging_credentials.id
  secret_string = jsonencode({
    rabbitmq_host           = aws_instance.messaging.private_ip
    rabbitmq_port           = 5672
    rabbitmq_username       = "vidasalud"
    rabbitmq_password       = var.db_password
    rabbitmq_vhost          = "/"
    kafka_bootstrap_servers = "${aws_instance.messaging.private_ip}:9092,${aws_instance.messaging.private_ip}:9093,${aws_instance.messaging.private_ip}:9094"
  })

  lifecycle {
    ignore_changes = [secret_string]
  }
}
