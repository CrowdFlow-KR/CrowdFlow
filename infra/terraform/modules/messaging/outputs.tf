output "bootstrap_brokers" {
  description = "host:port for KAFKA_BOOTSTRAP_SERVERS"
  value       = "${local.host}:9092"
}

output "security_group_id" {
  value = aws_security_group.this.id
}

output "service_name" {
  value = aws_ecs_service.kafka.name
}
