output "bootstrap_brokers" {
  description = "Comma-separated host:port list for KAFKA_BOOTSTRAP_SERVERS"
  value       = var.client_broker_encryption == "TLS" ? aws_msk_cluster.this.bootstrap_brokers_tls : aws_msk_cluster.this.bootstrap_brokers
}

output "security_group_id" {
  value = aws_security_group.this.id
}

output "cluster_arn" {
  value = aws_msk_cluster.this.arn
}
