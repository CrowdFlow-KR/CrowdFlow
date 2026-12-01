# Learner Lab does not allow creating IAM roles: reuse the lab role.
data "aws_iam_role" "lab" {
  name = "LabRole"
}

data "aws_caller_identity" "current" {}

# ---------------------------------------------------------------------------
# Hub-and-Spoke inside the account: hub = bastion, spoke = QA workloads.
# The Transit Gateway cannot join different Learner Lab accounts; those talk over
# HTTPS through each account's API Gateway.
# ---------------------------------------------------------------------------
module "hub_network" {
  source   = "../../modules/network"
  name     = "${local.name}-hub"
  vpc_cidr = local.account.hub_cidr
}

module "qa_network" {
  source   = "../../modules/network"
  name     = local.name
  vpc_cidr = local.account.spoke_cidr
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
    qa = {
      vpc_id          = module.qa_network.vpc_id
      cidr            = module.qa_network.vpc_cidr
      subnet_ids      = module.qa_network.private_subnet_ids
      route_table_ids = module.qa_network.route_table_ids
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
}

# ---------------------------------------------------------------------------
# Load balancer: path-based routing to EC2 (Nginx reverse proxy) and ECS
# ---------------------------------------------------------------------------
module "alb" {
  source = "../../modules/load-balancer"

  name              = local.name
  vpc_id            = module.qa_network.vpc_id
  vpc_cidr          = module.qa_network.vpc_cidr
  public_subnet_ids = module.qa_network.public_subnet_ids
  default_target    = "web"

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
    }
    venue = {
      port          = 8082
      target_type   = "ip"
      health_path   = "/actuator/health/readiness"
      path_patterns = ["/api/venues", "/api/venues/*"]
      priority      = 20
    }
  }
}

# ---------------------------------------------------------------------------
# EC2: one container per machine behind an Nginx reverse proxy
# ---------------------------------------------------------------------------
module "web" {
  source = "../../modules/ec2"

  name                 = "${local.name}-web"
  vpc_id               = module.qa_network.vpc_id
  subnet_id            = module.qa_network.public_subnet_ids[0]
  instance_type        = var.instance_type
  key_name             = var.key_name
  iam_instance_profile = var.iam_instance_profile

  app_image = "hashicorp/http-echo:1.0.0"
  app_args  = "-listen=:5678 -text=\"Hello from EC2 behind the Nginx reverse proxy\""
  app_port  = 5678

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
# Microservices: ECS Fargate (Spot in QA). State lives in managed services (ADR-9):
# auth -> RDS PostgreSQL, venue -> Supabase (PaaS), events -> Amazon MSK.
# ---------------------------------------------------------------------------
locals {
  ecr_registry = "${data.aws_caller_identity.current.account_id}.dkr.ecr.${var.region}.amazonaws.com"

  # venue is only deployed once its Supabase database is configured (see terraform.tfvars.example).
  deploy_venue = var.venue_database != null

  services = merge(
    {
      auth = {
        image                      = "${local.ecr_registry}/crowdflow/auth:${var.image_tag}"
        container_port             = 8081
        target_group_arn           = module.alb.target_group_arns["auth"]
        cpu                        = 512
        memory                     = 1024
        health_check_grace_seconds = 120
        environment = {
          DB_URL               = module.auth_db.jdbc_url
          DB_USER              = module.auth_db.username
          ADMIN_EMAIL          = var.admin_email
          CORS_ALLOWED_ORIGINS = join(",", var.cors_allowed_origins)
        }
        secrets = {
          DB_PASSWORD     = "${module.auth_db.secret_arn}:password::"
          ADMIN_PASSWORD  = "${aws_secretsmanager_secret.auth.arn}:adminPassword::"
          JWT_PRIVATE_KEY = "${aws_secretsmanager_secret.auth.arn}:jwtPrivateKey::"
          JWT_PUBLIC_KEY  = "${aws_secretsmanager_secret.auth.arn}:jwtPublicKey::"
        }
      }
    },
    local.deploy_venue ? {
      venue = {
        image                      = "${local.ecr_registry}/crowdflow/venue:${var.image_tag}"
        container_port             = 8082
        target_group_arn           = module.alb.target_group_arns["venue"]
        cpu                        = 512
        memory                     = 1024
        health_check_grace_seconds = 120
        environment = {
          DB_URL                  = var.venue_database.jdbc_url
          DB_USER                 = var.venue_database.username
          KAFKA_BOOTSTRAP_SERVERS = module.kafka.bootstrap_brokers
          # Public keys of auth, read through the ALB (no call to auth per request).
          AUTH_JWKS_URI        = "http://${module.alb.dns_name}/.well-known/jwks.json"
          CORS_ALLOWED_ORIGINS = join(",", var.cors_allowed_origins)
        }
        secrets = {
          DB_PASSWORD = "${aws_secretsmanager_secret.venue[0].arn}:dbPassword::"
        }
      }
    } : {}
  )
}

module "ecs" {
  source = "../../modules/ecs"

  name                  = local.name
  vpc_id                = module.qa_network.vpc_id
  subnet_ids            = module.qa_network.public_subnet_ids
  alb_security_group_id = module.alb.security_group_id
  task_role_arn         = data.aws_iam_role.lab.arn
  region                = var.region
  services              = local.services

  # The target groups must be attached to the listener before the services register tasks.
  depends_on = [module.alb]
}

# --- auth: RDS PostgreSQL in the private subnets ---------------------------
module "auth_db" {
  source = "../../modules/database"

  name          = "${local.name}-auth"
  vpc_id        = module.qa_network.vpc_id
  subnet_ids    = module.qa_network.private_subnet_ids
  database_name = "auth"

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
  recovery_window_in_days = 0 # QA: can be recreated right after a destroy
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

# --- venue: Supabase (the PaaS of requirement 6) ----------------------------
resource "aws_secretsmanager_secret" "venue" {
  count = local.deploy_venue ? 1 : 0

  name                    = "${local.name}/venue"
  description             = "venue: Supabase database password"
  recovery_window_in_days = 0
  tags                    = { Service = "venue" }
}

resource "aws_secretsmanager_secret_version" "venue" {
  count = local.deploy_venue ? 1 : 0

  secret_id     = aws_secretsmanager_secret.venue[0].id
  secret_string = jsonencode({ dbPassword = var.venue_database.password })
}

# --- Events: Amazon MSK -----------------------------------------------------
module "kafka" {
  source = "../../modules/messaging"

  name                       = local.name
  vpc_id                     = module.qa_network.vpc_id
  subnet_ids                 = module.qa_network.private_subnet_ids
  allowed_security_group_ids = { ecs = module.ecs.security_group_id }
}

# ---------------------------------------------------------------------------
# Serverless: Lambda behind API Gateway
# ---------------------------------------------------------------------------
module "status_function" {
  source = "../../modules/lambda"

  name        = "${local.name}-status"
  source_dir  = "${path.root}/../../functions/status"
  role_arn    = data.aws_iam_role.lab.arn
  environment = { ENVIRONMENT = "qa" }
}

# ---------------------------------------------------------------------------
# API Gateway: single public entry point
# ---------------------------------------------------------------------------
module "api_gateway" {
  source = "../../modules/api-gateway"

  name         = local.name
  alb_dns_name = module.alb.dns_name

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

  prefix = "crowdflow"
  services = [
    "auth", "venue", "camera", "detection", "density", "data-collector", "analytics",
    "prediction", "evacuation", "alert", "notification", "report", "assistant",
  ]
}
