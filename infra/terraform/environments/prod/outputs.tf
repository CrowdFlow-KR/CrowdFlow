output "api_endpoint" {
  description = "Single public entry point (API Gateway)"
  value       = module.api_gateway.endpoint
}

output "test_urls" {
  value = {
    web_app   = "${module.api_gateway.endpoint}/"
    login     = "POST ${module.api_gateway.endpoint}/api/auth/login"
    jwks      = "${module.api_gateway.endpoint}/.well-known/jwks.json"
    venues    = "${module.api_gateway.endpoint}/api/venues"
    lambda    = "${module.api_gateway.endpoint}/lambda/status"
    n8n       = module.n8n.url
    n8n_audit = "${module.n8n.url}/webhook/venue-audit"
  }
}

output "admin_email" {
  value = var.admin_email
}

output "admin_password" {
  description = "Password of the first Super Admin. Read it with: ./tf.sh <account> output -raw admin_password"
  value       = random_password.admin.result
  sensitive   = true
}

output "alb_dns_name" {
  value = module.alb.dns_name
}

output "bastion_public_ip" {
  description = "Public IP of the bastion: an Elastic IP in Prod, the instance's own IP in QA"
  value       = module.bastion.public_ip
}

output "web_private_ip" {
  value = module.web.private_ip
}

output "ssh_via_bastion" {
  description = "Run from the folder that holds this lab's labsuser.pem (Git Bash or PowerShell)"
  value       = "ssh -i labsuser.pem -o ProxyCommand=\"ssh -i labsuser.pem -W %h:%p ubuntu@${module.bastion.public_ip}\" ubuntu@${module.web.private_ip}"
}

output "auth_db_tunnel" {
  description = "Opens localhost:15432 -> auth RDS through the bastion (then psql -h localhost -p 15432 -U crowdflow auth)"
  value       = "ssh -i labsuser.pem -N -L 15432:${module.auth_db.address}:5432 ubuntu@${module.bastion.public_ip}"
}

output "kafka_bootstrap_brokers" {
  value = module.kafka.bootstrap_brokers
}

output "ecs_cluster" {
  value = module.ecs.cluster_name
}

output "account" {
  value = {
    workspace      = terraform.workspace
    learner_lab    = local.account.lab
    aws_account_id = data.aws_caller_identity.current.account_id
  }
}

output "ecr_registry" {
  value = local.ecr_registry
}

output "ecr_repository_urls" {
  value = module.ecr.repository_urls
}

# --- Inventory (requirement 9): what was created, printed by `terraform output` ---
output "vpcs" {
  value = {
    workload = { id = module.app_network.vpc_id, cidr = module.app_network.vpc_cidr }
    hub      = { id = module.hub_network.vpc_id, cidr = module.hub_network.vpc_cidr }
  }
}

output "availability_zones" {
  value = module.app_network.availability_zones
}

output "subnets" {
  value = {
    public  = module.app_network.public_subnet_ids
    private = module.app_network.private_subnet_ids
  }
}

output "security_groups" {
  value = {
    alb       = module.alb.security_group_id
    ecs_tasks = module.ecs.security_group_id
    web       = module.web.security_group_id
    bastion   = module.bastion.security_group_id
    endpoints = module.endpoints.security_group_id
    auth_db   = module.auth_db.security_group_id
    venue_db  = module.venue_db.security_group_id
    n8n       = module.n8n.security_group_id
    kafka     = module.kafka.security_group_id
  }
}

output "target_groups" {
  value = module.alb.target_group_arns
}

output "alb" {
  value = {
    dns_name = module.alb.dns_name
    internal = var.private_entry
  }
}

output "instances" {
  description = "EC2 instances and their IPs"
  value = {
    count = 2
    bastion = {
      public_ip     = module.bastion.public_ip
      private_ip    = module.bastion.private_ip
      elastic_ip    = module.bastion.has_elastic_ip
      instance_type = var.bastion_instance_type
    }
    web = {
      private_ip    = module.web.private_ip
      instance_type = var.instance_type
    }
  }
}

output "ecs_services" {
  description = "Tasks per microservice: starting count and autoscaling range"
  value = {
    desired_tasks = module.ecs.desired_counts
    autoscaling   = module.ecs.autoscaling
    total_tasks   = sum(values(module.ecs.desired_counts))
  }
}

# Read by ci/init.sh so an infra-only apply keeps the deployed images.
output "image_tag" {
  value = var.image_tag
}

output "web_image_tag" {
  value = var.web_image_tag
}
