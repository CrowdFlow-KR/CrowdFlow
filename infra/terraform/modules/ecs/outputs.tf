output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "security_group_id" {
  description = "Security group of the tasks (allow it in databases and brokers)"
  value       = aws_security_group.tasks.id
}

output "service_names" {
  value = [for service in aws_ecs_service.this : service.name]
}

output "cluster_arn" {
  value = aws_ecs_cluster.this.arn
}
