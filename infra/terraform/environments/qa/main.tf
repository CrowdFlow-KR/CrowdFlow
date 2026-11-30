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
    echo = {
      port          = 5678
      target_type   = "ip"
      path_patterns = ["/echo", "/echo/*"]
      priority      = 10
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
# Containers: ECS Fargate Spot
# ---------------------------------------------------------------------------
module "ecs" {
  source = "../../modules/ecs"

  name                  = local.name
  vpc_id                = module.qa_network.vpc_id
  subnet_ids            = module.qa_network.public_subnet_ids
  alb_security_group_id = module.alb.security_group_id
  task_role_arn         = data.aws_iam_role.lab.arn

  services = {
    echo = {
      image            = "hashicorp/http-echo:1.0.0"
      command          = ["-listen=:5678", "-text=Hello from ECS Fargate Spot"]
      container_port   = 5678
      target_group_arn = module.alb.target_group_arns["echo"]
    }
  }

  # The target group must be attached to the listener before the service registers tasks.
  depends_on = [module.alb]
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
