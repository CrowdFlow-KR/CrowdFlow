output "url" {
  description = "Public URL of the environment"
  value       = "http://${aws_elastic_beanstalk_environment.this.cname}"
}

output "security_group_id" {
  description = "Allow it in the databases and brokers the app uses"
  value       = aws_security_group.this.id
}

output "version_label" {
  value = aws_elastic_beanstalk_application_version.this.name
}

output "private_url" {
  description = "http://<private IP> of the instance, for services in private subnets (empty until it runs)"
  value       = length(data.aws_instances.this.private_ips) > 0 ? "http://${data.aws_instances.this.private_ips[0]}" : ""
}
