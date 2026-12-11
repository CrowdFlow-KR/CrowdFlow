# Learner Lab does not allow creating IAM roles: reuse the lab role.
data "aws_iam_role" "lab" {
  name = "LabRole"
}

data "aws_caller_identity" "current" {}

# ---------------------------------------------------------------------------
# Hub-and-Spoke inside the account: hub = bastion, spoke = Prod workloads.
# The Transit Gateway cannot join different Learner Lab accounts; those talk over
# HTTPS through each account's API Gateway.
# ---------------------------------------------------------------------------
module "hub_network" {
  source   = "../../modules/network"
  name     = "${local.name}-hub"
  vpc_cidr = local.account.hub_cidr
}

module "app_network" {
  source   = "../../modules/network"
  name     = local.name
  vpc_cidr = local.account.spoke_cidr
  az_count = var.az_count
}

module "transit_gateway" {
  source = "../../modules/transit-gateway"
  name   = local.name

  vpcs = {
    hub = {
      vpc_id          = module.hub_network.vpc_id
      cidr            = module.hub_network.vpc_cidr
      subnet_ids      = module.hub_network.private_subnet_ids
      route_table_ids = module.hub_network.route_table_ids
    }
    app = {
      vpc_id          = module.app_network.vpc_id
      cidr            = module.app_network.vpc_cidr
      subnet_ids      = module.app_network.private_subnet_ids
      route_table_ids = module.app_network.route_table_ids
    }
  }
}

# ---------------------------------------------------------------------------
# Bastion: the only SSH entry point, placed in the hub
# ---------------------------------------------------------------------------
module "bastion" {
  source = "../../modules/bastion"

  name              = "${local.name}-hub"
  vpc_id            = module.hub_network.vpc_id
  subnet_id         = module.hub_network.public_subnet_ids[0]
  key_name          = var.key_name
  ssh_allowed_cidrs = var.ssh_allowed_cidrs
  instance_type     = var.bastion_instance_type
  elastic_ip        = var.bastion_elastic_ip
}

# ---------------------------------------------------------------------------
# Load balancer: path-based routing to EC2 (Nginx reverse proxy) and ECS.
# Internal (private subnets): only API Gateway reaches it, through its VPC link.
# ---------------------------------------------------------------------------
module "alb" {
  source = "../../modules/load-balancer"

  name           = local.name
  vpc_id         = module.app_network.vpc_id
  vpc_cidr       = module.app_network.vpc_cidr
  subnet_ids     = var.private_entry ? module.app_network.private_subnet_ids : module.app_network.public_subnet_ids
  internal       = var.private_entry
  default_target = "web"

  targets = {
    web = {
      port        = 80
      target_type = "instance"
      health_path = "/healthz"
    }
    auth = {
      port          = 8081
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/auth/*", "/.well-known/*"]
      priority      = 10
      direct_port   = true
    }
    venue = {
      port          = 8082
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/venues", "/api/venues/*"]
      priority      = 20
      direct_port   = true
    }
    alert = {
      port          = 8084
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/alerts", "/api/alerts/*"]
      priority      = 30
      direct_port   = true
    }
    notification = {
      port          = 8085
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/notifications/*"]
      priority      = 40
      direct_port   = true
    }
  }
}

# ---------------------------------------------------------------------------
# EC2: one container per machine behind an Nginx reverse proxy
# ---------------------------------------------------------------------------
module "web" {
  source = "../../modules/ec2"

  name                 = "${local.name}-web"
  vpc_id               = module.app_network.vpc_id
  subnet_id            = module.app_network.public_subnet_ids[0]
  instance_type        = var.instance_type
  key_name             = var.key_name
  iam_instance_profile = var.iam_instance_profile

  # The web app (apps/web), served from the same origin as the API: no CORS for the browser.
  app_image    = "${local.ecr_registry}/crowdflow/web:${var.web_image_tag}"
  app_port     = 8080
  ecr_registry = local.ecr_registry

  ingress_rules = {
    "HTTP from the ALB" = {
      port                     = 80
      source_security_group_id = module.alb.security_group_id
    }
    "SSH only from the hub (bastion)" = {
      port = 22
      cidr = local.account.hub_cidr
    }
  }
}

resource "aws_lb_target_group_attachment" "web" {
  target_group_arn = module.alb.target_group_arns["web"]
  target_id        = module.web.instance_id
  port             = 80
}

# ---------------------------------------------------------------------------
# Microservices: ECS Fargate (on-demand in Prod, see service_spot). State lives in managed services (ADR-9):
# auth and venue -> RDS PostgreSQL (one instance each). Kafka runs as a container (MSK is blocked).
# ---------------------------------------------------------------------------
locals {
  # The web app is served by the API Gateway itself: behind the ALB the services see another Host,
  # so Spring treats those calls as cross-origin and the gateway origin must be allowed too.
  cors_allowed_origins = join(",", concat(var.cors_allowed_origins, [module.api_gateway.endpoint]))

  ecr_registry = "${data.aws_caller_identity.current.account_id}.dkr.ecr.${var.region}.amazonaws.com"

  services = {
    auth = {
      image                      = "${local.ecr_registry}/crowdflow/auth:${var.image_tag}"
      container_port             = 8081
      target_group_arn           = module.alb.target_group_arns["auth"]
      cpu                        = var.service_cpu
      memory                     = var.service_memory
      autoscaling                = var.service_autoscaling
      health_check_grace_seconds = 120
      desired_count              = var.service_desired_count
      spot                       = var.service_spot
      environment = {
        DB_URL               = module.auth_db.jdbc_url
        DB_USER              = module.auth_db.username
        ADMIN_EMAIL          = var.admin_email
        CORS_ALLOWED_ORIGINS = local.cors_allowed_origins
        # user.created for the n8n onboarding workflow (WF3)
        EVENTS_ENABLED          = "true"
        KAFKA_BOOTSTRAP_SERVERS = module.kafka.bootstrap_brokers
      }
      secrets = {
        DB_PASSWORD     = "${module.auth_db.secret_arn}:password::"
        ADMIN_PASSWORD  = "${aws_secretsmanager_secret.auth.arn}:adminPassword::"
        JWT_PRIVATE_KEY = "${aws_secretsmanager_secret.auth.arn}:jwtPrivateKey::"
        JWT_PUBLIC_KEY  = "${aws_secretsmanager_secret.auth.arn}:jwtPublicKey::"
      }
    }
    venue = {
      image                      = "${local.ecr_registry}/crowdflow/venue:${var.image_tag}"
      container_port             = 8082
      target_group_arn           = module.alb.target_group_arns["venue"]
      cpu                        = var.service_cpu
      memory                     = var.service_memory
      autoscaling                = var.service_autoscaling
      health_check_grace_seconds = 120
      desired_count              = var.service_desired_count
      spot                       = var.service_spot
      environment = {
        DB_URL                  = module.venue_db.jdbc_url
        DB_USER                 = module.venue_db.username
        KAFKA_BOOTSTRAP_SERVERS = module.kafka.bootstrap_brokers
        # Public keys of auth, read through the ALB (no call to auth per request).
        AUTH_JWKS_URI        = "http://${module.alb.dns_name}/.well-known/jwks.json"
        CORS_ALLOWED_ORIGINS = local.cors_allowed_origins
      }
      secrets = {
        DB_PASSWORD = "${module.venue_db.secret_arn}:password::"
      }
    }
    alert = {
      image                      = "${local.ecr_registry}/crowdflow/alert:${var.image_tag}"
      container_port             = 8084
      target_group_arn           = module.alb.target_group_arns["alert"]
      cpu                        = var.service_cpu
      memory                     = var.service_memory
      autoscaling                = var.service_autoscaling
      desired_count              = var.service_desired_count
      spot                       = var.service_spot
      health_check_grace_seconds = 120
      environment = {
        # Alerts in DynamoDB, reached through the gateway endpoint; the task role (LabRole) signs the calls.
        ALERTS_TABLE            = aws_dynamodb_table.alerts.name
        AWS_REGION              = var.region
        KAFKA_BOOTSTRAP_SERVERS = module.kafka.bootstrap_brokers
        # Zone capacities from venue, through the internal ALB (circuit breaker in the service, ADR-14).
        VENUE_URL            = module.alb.direct_urls["venue"]
        AUTH_JWKS_URI        = "http://${module.alb.dns_name}/.well-known/jwks.json"
        CORS_ALLOWED_ORIGINS = local.cors_allowed_origins
      }
      secrets = {}
    }
    notification = {
      image                      = "${local.ecr_registry}/crowdflow/notification:${var.image_tag}"
      container_port             = 8085
      target_group_arn           = module.alb.target_group_arns["notification"]
      cpu                        = var.service_cpu
      memory                     = var.service_memory
      autoscaling                = var.service_autoscaling
      desired_count              = var.service_desired_count
      spot                       = var.service_spot
      health_check_grace_seconds = 120
      environment = {
        DB_URL                  = module.notification_db.jdbc_url
        DB_USER                 = module.notification_db.username
        KAFKA_BOOTSTRAP_SERVERS = module.kafka.bootstrap_brokers
        # WF1 alert-dispatch webhook on the n8n environment (saga step 2, ADR-15).
        N8N_URL              = module.n8n.private_url
        AUTH_JWKS_URI        = "http://${module.alb.dns_name}/.well-known/jwks.json"
        CORS_ALLOWED_ORIGINS = local.cors_allowed_origins
      }
      secrets = {
        DB_PASSWORD = "${module.notification_db.secret_arn}:password::"
      }
    }
  }
}

module "ecs" {
  source = "../../modules/ecs"

  name                  = local.name
  vpc_id                = module.app_network.vpc_id
  subnet_ids            = module.app_network.private_subnet_ids
  alb_security_group_id = module.alb.security_group_id
  task_role_arn         = data.aws_iam_role.lab.arn
  region                = var.region
  services              = local.services

  # The target groups must be attached to the listener before the services register tasks,
  # and private tasks need the endpoints to pull their image.
  depends_on = [module.alb, module.endpoints]
}

# Private subnets have no internet route: ECR, logs and secrets are reached through endpoints.
module "endpoints" {
  source = "../../modules/vpc-endpoints"

  name            = local.name
  vpc_id          = module.app_network.vpc_id
  vpc_cidr        = module.app_network.vpc_cidr
  subnet_ids      = slice(module.app_network.private_subnet_ids, 0, var.endpoint_az_count)
  route_table_ids = [module.app_network.private_route_table_id]
  region          = var.region
}

# --- auth: RDS PostgreSQL in the private subnets ---------------------------
module "auth_db" {
  source = "../../modules/database"

  name          = "${local.name}-auth"
  vpc_id        = module.app_network.vpc_id
  subnet_ids    = module.app_network.private_subnet_ids
  database_name = "auth"

  instance_class        = var.db_instance_class
  multi_az              = var.db_multi_az
  backup_retention_days = var.db_backup_retention_days
  deletion_protection   = var.deletion_protection

  allowed_security_group_ids = { ecs = module.ecs.security_group_id }
  # Admins reach it with an SSH tunnel through the bastion (hub VPC, over the Transit Gateway).
  allowed_cidrs = { bastion = local.account.hub_cidr }
}

# Application secrets of auth: first Super Admin and the RS256 key pair that signs the tokens.
resource "random_password" "admin" {
  length  = 24
  special = false
}

resource "tls_private_key" "jwt" {
  algorithm = "RSA"
  rsa_bits  = 2048
}

resource "aws_secretsmanager_secret" "auth" {
  name                    = "${local.name}/auth"
  description             = "auth: bootstrap Super Admin password and JWT signing keys"
  recovery_window_in_days = var.deletion_protection ? 7 : 0
  tags                    = { Service = "auth" }
}

resource "aws_secretsmanager_secret_version" "auth" {
  secret_id = aws_secretsmanager_secret.auth.id
  secret_string = jsonencode({
    adminPassword = random_password.admin.result
    jwtPrivateKey = tls_private_key.jwt.private_key_pem_pkcs8
    jwtPublicKey  = tls_private_key.jwt.public_key_pem
  })
}

# --- venue: its own RDS PostgreSQL instance (database per service) --------
module "venue_db" {
  source = "../../modules/database"

  name          = "${local.name}-venue"
  vpc_id        = module.app_network.vpc_id
  subnet_ids    = module.app_network.private_subnet_ids
  database_name = "venue"

  instance_class        = var.db_instance_class
  multi_az              = var.db_multi_az
  backup_retention_days = var.db_backup_retention_days
  deletion_protection   = var.deletion_protection

  allowed_security_group_ids = { ecs = module.ecs.security_group_id }
  allowed_cidrs              = { bastion = local.account.hub_cidr }
}

# --- notification: its own RDS PostgreSQL instance (channels and delivery log) --------
module "notification_db" {
  source = "../../modules/database"

  name          = "${local.name}-notification"
  vpc_id        = module.app_network.vpc_id
  subnet_ids    = module.app_network.private_subnet_ids
  database_name = "notification"

  allowed_security_group_ids = { ecs = module.ecs.security_group_id }
  allowed_cidrs              = { bastion = local.account.hub_cidr }
}

# --- alert: DynamoDB table (key-value access by alert id, query by venue) --------
resource "aws_dynamodb_table" "alerts" {
  name         = "${local.name}-alerts"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "id"

  attribute {
    name = "id"
    type = "S"
  }

  attribute {
    name = "venueId"
    type = "S"
  }

  global_secondary_index {
    name            = "byVenue"
    hash_key        = "venueId"
    projection_type = "ALL"
  }

  point_in_time_recovery {
    enabled = true
  }

  tags = { Service = "alert" }
}

# --- Events: Kafka on ECS Fargate (MSK is not allowed in the Learner Lab) ---
module "kafka" {
  source = "../../modules/messaging"

  name                       = local.name
  vpc_id                     = module.app_network.vpc_id
  subnet_ids                 = module.app_network.public_subnet_ids
  lb_subnet_ids              = module.app_network.private_subnet_ids
  cluster_arn                = module.ecs.cluster_arn
  execution_role_arn         = data.aws_iam_role.lab.arn
  region                     = var.region
  allowed_security_group_ids = { ecs = module.ecs.security_group_id, n8n = module.n8n.security_group_id }
}

# ---------------------------------------------------------------------------
# n8n on Elastic Beanstalk (PaaS, requirements 6 and 20). It consumes venue.changed from Kafka;
# its own data and the audit log live in the "automation" RDS database (ADR-4, ADR-9).
# ---------------------------------------------------------------------------
module "automation_db" {
  source = "../../modules/database"

  name          = "${local.name}-automation"
  vpc_id        = module.app_network.vpc_id
  subnet_ids    = module.app_network.private_subnet_ids
  database_name = "automation"

  instance_class        = var.db_instance_class
  multi_az              = var.db_multi_az
  backup_retention_days = var.db_backup_retention_days
  deletion_protection   = var.deletion_protection

  allowed_security_group_ids = { n8n = module.n8n.security_group_id }
  allowed_cidrs              = { bastion = local.account.hub_cidr }
}

resource "random_id" "n8n_encryption_key" {
  byte_length = 32
}

locals {
  n8n_dir = "${path.root}/../../../../automation/n8n"
}

module "n8n" {
  source = "../../modules/elastic-beanstalk"

  name             = "${local.name}-n8n"
  description      = "CrowdFlow automation: venue audit, user onboarding and health monitor"
  vpc_id           = module.app_network.vpc_id
  subnet_ids       = module.app_network.public_subnet_ids
  instance_type    = var.n8n_instance_type
  instance_profile = var.iam_instance_profile
  service_role_arn = data.aws_iam_role.lab.arn

  files = merge(
    {
      "docker-compose.yml" = file("${local.n8n_dir}/aws/docker-compose.yml")
      "import.sh"          = file("${local.n8n_dir}/import.sh")
      "automation.sql"     = file("${path.root}/../../../../deploy/local/postgres/automation.sql")
    },
    { for f in fileset("${local.n8n_dir}/workflows", "*.json") : "workflows/${f}" => file("${local.n8n_dir}/workflows/${f}") },
  )

  environment = {
    N8N_ENCRYPTION_KEY = random_id.n8n_encryption_key.hex
    KAFKA_BROKERS      = module.kafka.bootstrap_brokers
    AUDIT_DB_HOST      = module.automation_db.address
    AUDIT_DB_PORT      = tostring(module.automation_db.port)
    AUDIT_DB_NAME      = "automation"
    AUDIT_DB_USER      = module.automation_db.username
    AUDIT_DB_PASSWORD  = module.automation_db.password
    # WF4 health monitor: the services' monitoring listeners on the internal ALB
    AUTH_HEALTH_URL         = "${module.alb.direct_urls["auth"]}/actuator/health"
    VENUE_HEALTH_URL        = "${module.alb.direct_urls["venue"]}/actuator/health"
    ALERT_HEALTH_URL        = "${module.alb.direct_urls["alert"]}/actuator/health"
    NOTIFICATION_HEALTH_URL = "${module.alb.direct_urls["notification"]}/actuator/health"
  }
}

# ---------------------------------------------------------------------------
# Serverless: Lambda behind API Gateway
# ---------------------------------------------------------------------------
module "status_function" {
  source = "../../modules/lambda"

  name        = "${local.name}-status"
  source_dir  = "${path.root}/../../functions/status"
  role_arn    = data.aws_iam_role.lab.arn
  environment = { ENVIRONMENT = "prod" }
}

# ---------------------------------------------------------------------------
# API Gateway: single public entry point
# ---------------------------------------------------------------------------
module "api_gateway" {
  source = "../../modules/api-gateway"

  name = local.name

  throttling_rate_limit  = var.api_rate_limit
  throttling_burst_limit = var.api_burst_limit

  # Private entry: the gateway reaches the internal ALB through a VPC link.
  alb_dns_name = var.private_entry ? null : module.alb.dns_name
  vpc_link = var.private_entry ? {
    vpc_id       = module.app_network.vpc_id
    vpc_cidr     = module.app_network.vpc_cidr
    subnet_ids   = module.app_network.private_subnet_ids
    listener_arn = module.alb.listener_arn
  } : null

  lambda_routes = {
    "GET /lambda/status" = {
      function_name = module.status_function.function_name
      invoke_arn    = module.status_function.invoke_arn
    }
  }
}

# ---------------------------------------------------------------------------
# Container registry: one ECR repository per microservice
# ---------------------------------------------------------------------------
module "ecr" {
  source = "../../modules/ecr"

  prefix   = "crowdflow"
  services = ["web", "auth", "venue", "alert", "notification"]
}
