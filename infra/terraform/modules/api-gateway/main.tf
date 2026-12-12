# Single public entry point (HTTP API):
#   ANY /, ANY /{proxy+} -> VPC link -> internal ALB -> ECS / EC2 targets
#   (or the ALB's public DNS when no VPC link is given)
#   <lambda routes> -> Lambda functions

resource "aws_apigatewayv2_api" "this" {
  name          = "${var.name}-api"
  protocol_type = "HTTP"
}

resource "aws_cloudwatch_log_group" "access" {
  name              = "/apigateway/${var.name}"
  retention_in_days = 7
}

resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.this.id
  name        = "$default"
  auto_deploy = true

  # Requests per second the whole API accepts; above it the gateway answers 429.
  default_route_settings {
    throttling_burst_limit = var.throttling_burst_limit
    throttling_rate_limit  = var.throttling_rate_limit
  }

  access_log_settings {
    destination_arn = aws_cloudwatch_log_group.access.arn
    format = jsonencode({
      requestId = "$context.requestId"
      ip        = "$context.identity.sourceIp"
      method    = "$context.httpMethod"
      path      = "$context.path"
      status    = "$context.status"
      latencyMs = "$context.responseLatency"
    })
  }
}

# --- Default route: everything else goes to the load balancer ---
# Private (vpc_link set): API Gateway reaches the internal ALB through a VPC link, so the ALB has no
# public address and the gateway is the only way in. Public: it calls the ALB over its public DNS.
locals {
  private = var.vpc_link != null
}

resource "aws_security_group" "vpc_link" {
  count = local.private ? 1 : 0

  name        = "${var.name}-vpc-link-sg"
  description = "API Gateway VPC link to the internal ALB"
  vpc_id      = var.vpc_link.vpc_id

  tags = { Name = "${var.name}-vpc-link-sg" }
}

resource "aws_vpc_security_group_egress_rule" "vpc_link_to_alb" {
  count = local.private ? 1 : 0

  security_group_id = aws_security_group.vpc_link[0].id
  description       = "HTTP to the internal ALB"
  ip_protocol       = "tcp"
  from_port         = 80
  to_port           = 80
  cidr_ipv4         = var.vpc_link.vpc_cidr
}

resource "aws_apigatewayv2_vpc_link" "this" {
  count = local.private ? 1 : 0

  name               = "${var.name}-vpc-link"
  subnet_ids         = var.vpc_link.subnet_ids
  security_group_ids = [aws_security_group.vpc_link[0].id]
}

# The private integration forwards the original path, so "/" and "/{proxy+}" share it.
resource "aws_apigatewayv2_integration" "alb_private" {
  count = local.private ? 1 : 0

  api_id               = aws_apigatewayv2_api.this.id
  integration_type     = "HTTP_PROXY"
  integration_method   = "ANY"
  connection_type      = "VPC_LINK"
  connection_id        = aws_apigatewayv2_vpc_link.this[0].id
  integration_uri      = var.vpc_link.listener_arn
  timeout_milliseconds = 29000
}

resource "aws_apigatewayv2_integration" "alb" {
  count = local.private ? 0 : 1

  api_id               = aws_apigatewayv2_api.this.id
  integration_type     = "HTTP_PROXY"
  integration_method   = "ANY"
  integration_uri      = "http://${var.alb_dns_name}/{proxy}"
  timeout_milliseconds = 29000
}

# "/{proxy+}" does not match the bare root, where the web app starts.
resource "aws_apigatewayv2_integration" "alb_root" {
  count = local.private ? 0 : 1

  api_id               = aws_apigatewayv2_api.this.id
  integration_type     = "HTTP_PROXY"
  integration_method   = "ANY"
  integration_uri      = "http://${var.alb_dns_name}/"
  timeout_milliseconds = 29000
}

resource "aws_apigatewayv2_route" "alb" {
  api_id    = aws_apigatewayv2_api.this.id
  route_key = "ANY /{proxy+}"
  target    = "integrations/${local.private ? aws_apigatewayv2_integration.alb_private[0].id : aws_apigatewayv2_integration.alb[0].id}"
}

resource "aws_apigatewayv2_route" "alb_root" {
  api_id    = aws_apigatewayv2_api.this.id
  route_key = "ANY /"
  target    = "integrations/${local.private ? aws_apigatewayv2_integration.alb_private[0].id : aws_apigatewayv2_integration.alb_root[0].id}"
}

# State written before the private integration existed.
moved {
  from = aws_apigatewayv2_integration.alb
  to   = aws_apigatewayv2_integration.alb[0]
}

moved {
  from = aws_apigatewayv2_integration.alb_root
  to   = aws_apigatewayv2_integration.alb_root[0]
}

# --- Lambda routes ---
resource "aws_apigatewayv2_integration" "lambda" {
  for_each = var.lambda_routes

  api_id                 = aws_apigatewayv2_api.this.id
  integration_type       = "AWS_PROXY"
  integration_uri        = each.value.invoke_arn
  payload_format_version = "2.0"
}

resource "aws_apigatewayv2_route" "lambda" {
  for_each = var.lambda_routes

  api_id    = aws_apigatewayv2_api.this.id
  route_key = each.key
  target    = "integrations/${aws_apigatewayv2_integration.lambda[each.key].id}"
}

resource "aws_lambda_permission" "api" {
  for_each = var.lambda_routes

  statement_id  = "AllowApiGateway-${md5(each.key)}"
  action        = "lambda:InvokeFunction"
  function_name = each.value.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.this.execution_arn}/*/*"
}
