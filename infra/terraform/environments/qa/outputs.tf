output "api_endpoint" {
  description = "Single public entry point (API Gateway)"
  value       = module.api_gateway.endpoint
}

output "test_urls" {
  value = {
    ec2_reverse_proxy = "${module.api_gateway.endpoint}/hello"
    ecs_fargate       = "${module.api_gateway.endpoint}/echo"
    lambda            = "${module.api_gateway.endpoint}/lambda/status"
  }
}

output "alb_dns_name" {
  value = module.alb.dns_name
}

output "bastion_public_ip" {
  value = module.bastion.public_ip
}

output "web_private_ip" {
  value = module.web.private_ip
}

output "ssh_via_bastion" {
  description = "Run from the folder that holds this lab's labsuser.pem (Git Bash or PowerShell)"
  value       = "ssh -i labsuser.pem -o ProxyCommand=\"ssh -i labsuser.pem -W %h:%p ubuntu@${module.bastion.public_ip}\" ubuntu@${module.web.private_ip}"
}

output "account" {
  value = {
    workspace      = terraform.workspace
    learner_lab    = local.account.lab
    aws_account_id = data.aws_caller_identity.current.account_id
  }
}

output "ecr_repository_urls" {
  value = module.ecr.repository_urls
}
