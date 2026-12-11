output "dns_name" {
  value = aws_lb.this.dns_name
}

output "security_group_id" {
  value = aws_security_group.this.id
}

output "target_group_arns" {
  value = { for key, tg in aws_lb_target_group.this : key => tg.arn }
}

output "listener_arn" {
  description = "HTTP listener, the target of the API Gateway VPC link integration"
  value       = aws_lb_listener.http.arn
}

output "arn" {
  value = aws_lb.this.arn
}

output "direct_urls" {
  description = "Base URL of each service's monitoring listener (inside the VPC only)"
  value       = { for key, target in local.direct : key => "http://${aws_lb.this.dns_name}:${target.port}" }
}
