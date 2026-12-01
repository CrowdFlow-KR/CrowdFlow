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
  description = "Elastic IP of the bastion (fixed)"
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
