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
  description = "Run with the lab key loaded in ssh-agent (ssh-add labsuser.pem)"
  value       = "ssh -A -J ubuntu@${module.bastion.public_ip} ubuntu@${module.web.private_ip}"
}

output "ecr_repository_urls" {
  value = module.ecr.repository_urls
}
