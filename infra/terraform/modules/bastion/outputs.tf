output "public_ip" {
  description = "Elastic IP: stays the same across stops and replacements"
  value       = aws_eip.this.public_ip
}

output "private_ip" {
  value = aws_instance.this.private_ip
}

output "security_group_id" {
  value = aws_security_group.this.id
}
