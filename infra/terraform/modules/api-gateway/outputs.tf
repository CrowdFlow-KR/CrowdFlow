output "endpoint" {
  value = aws_apigatewayv2_api.this.api_endpoint
}

output "vpc_link_id" {
  value = local.private ? aws_apigatewayv2_vpc_link.this[0].id : null
}
