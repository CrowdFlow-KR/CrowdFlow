# Private subnets have no route to the internet (no NAT Gateway in the Learner Lab). These endpoints
# let Fargate tasks in those subnets pull images from ECR, write logs and read their secrets.
#   Interface endpoints: ECR API, ECR registry, CloudWatch Logs, Secrets Manager (billed per hour and AZ).
#   Gateway endpoints: S3, where ECR keeps the image layers, and DynamoDB for the alert service (free).

resource "aws_security_group" "this" {
  name        = "${var.name}-endpoints-sg"
  description = "HTTPS from the VPC to the AWS service endpoints"
  vpc_id      = var.vpc_id

  tags = { Name = "${var.name}-endpoints-sg" }
}

resource "aws_vpc_security_group_ingress_rule" "https" {
  security_group_id = aws_security_group.this.id
  description       = "HTTPS from the VPC"
  ip_protocol       = "tcp"
  from_port         = 443
  to_port           = 443
  cidr_ipv4         = var.vpc_cidr
}

resource "aws_vpc_endpoint" "interface" {
  for_each = toset(var.interface_services)

  vpc_id              = var.vpc_id
  service_name        = "com.amazonaws.${var.region}.${each.key}"
  vpc_endpoint_type   = "Interface"
  subnet_ids          = var.subnet_ids
  security_group_ids  = [aws_security_group.this.id]
  private_dns_enabled = true

  tags = { Name = "${var.name}-${each.key}" }
}

resource "aws_vpc_endpoint" "s3" {
  vpc_id            = var.vpc_id
  service_name      = "com.amazonaws.${var.region}.s3"
  vpc_endpoint_type = "Gateway"
  route_table_ids   = var.route_table_ids

  tags = { Name = "${var.name}-s3" }
}

resource "aws_vpc_endpoint" "dynamodb" {
  vpc_id            = var.vpc_id
  service_name      = "com.amazonaws.${var.region}.dynamodb"
  vpc_endpoint_type = "Gateway"
  route_table_ids   = var.route_table_ids

  tags = { Name = "${var.name}-dynamodb" }
}
