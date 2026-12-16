output "address" {
  value = aws_db_instance.this.address
}

output "port" {
  value = aws_db_instance.this.port
}

output "jdbc_url" {
  description = "JDBC URL of the database created with the instance"
  value       = "jdbc:postgresql://${aws_db_instance.this.address}:${aws_db_instance.this.port}/${var.database_name}"
}

output "username" {
  value = var.username
}

output "secret_arn" {
  description = "Secrets Manager secret with username, password, host, port and dbname"
  value       = aws_secretsmanager_secret.master.arn
}

output "security_group_id" {
  value = aws_security_group.this.id
}

output "password" {
  description = "Master password, for clients that cannot read Secrets Manager (Beanstalk environment properties)"
  value       = random_password.master.result
  sensitive   = true
}
