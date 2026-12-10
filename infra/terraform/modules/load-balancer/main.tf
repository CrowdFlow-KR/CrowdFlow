resource "aws_security_group" "this" {
  name        = "${var.name}-alb-sg"
  description = var.internal ? "HTTP to the internal ALB from inside the VPC" : "Public HTTP to the ALB"
  vpc_id      = var.vpc_id

  tags = { Name = "${var.name}-alb-sg" }
}

# Internal: only the API Gateway VPC link and the workloads of the VPC reach it, so the gateway
# is the single entry point. Public: API Gateway calls it over its public DNS.
resource "aws_vpc_security_group_ingress_rule" "http" {
  security_group_id = aws_security_group.this.id
  description       = var.internal ? "HTTP from the VPC (API Gateway VPC link and services)" : "HTTP from the internet (API Gateway calls the ALB over its public DNS)"
  ip_protocol       = "tcp"
  from_port         = 80
  to_port           = 80
  cidr_ipv4         = var.internal ? var.vpc_cidr : "0.0.0.0/0"
}

resource "aws_vpc_security_group_egress_rule" "vpc" {
  security_group_id = aws_security_group.this.id
  description       = "Forward to targets inside the VPC"
  ip_protocol       = "-1"
  cidr_ipv4         = var.vpc_cidr
}

resource "aws_lb" "this" {
  name               = "${var.name}-alb"
  load_balancer_type = "application"
  internal           = var.internal
  security_groups    = [aws_security_group.this.id]
  subnets            = var.subnet_ids

  tags = { Name = "${var.name}-alb" }
}

resource "aws_lb_target_group" "this" {
  for_each = var.targets

  name        = "${var.name}-${each.key}"
  port        = each.value.port
  protocol    = "HTTP"
  target_type = each.value.target_type
  vpc_id      = var.vpc_id

  deregistration_delay = 30

  health_check {
    path                = each.value.health_path
    matcher             = "200-399"
    interval            = 15
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }

  tags = { Name = "${var.name}-${each.key}" }
}

resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.this.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this[var.default_target].arn
  }
}

# Path-based routing: one rule per target that declares path patterns.
resource "aws_lb_listener_rule" "path" {
  for_each = { for key, target in var.targets : key => target if length(target.path_patterns) > 0 }

  listener_arn = aws_lb_listener.http.arn
  priority     = each.value.priority

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.this[each.key].arn
  }

  condition {
    path_pattern {
      values = each.value.path_patterns
    }
  }
}
