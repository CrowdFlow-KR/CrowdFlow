output "public_ip" {
  description = "Elastic IP when enabled (stays the same across replacements), else the instance's public IP"
  value       = var.elastic_ip ? aws_eip.this[0].public_ip : aws_instance.this.public_ip
}

output "has_elastic_ip" {
  value = var.elastic_ip
}

output "private_ip" {
  value = aws_instance.this.private_ip
}

output "security_group_id" {
  value = aws_security_group.this.id
}
