# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
  mock_resource "aws_apigatewayv2_integration" {
    defaults = { id = "integration-1" }
  }
}

variables {
  name = "crowdflow-test"
}

run "private_entry_through_a_vpc_link" {
  command = plan

  variables {
    vpc_link = {
      vpc_id       = "vpc-123"
      vpc_cidr     = "10.11.0.0/16"
      subnet_ids   = ["subnet-private-a", "subnet-private-b"]
      listener_arn = "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/alb/1/2"
    }
  }

  assert {
    condition     = aws_apigatewayv2_integration.alb_private[0].connection_type == "VPC_LINK"
    error_message = "the default route reaches the ALB through the VPC link"
  }

  assert {
    condition     = aws_apigatewayv2_integration.alb_private[0].integration_uri == "arn:aws:elasticloadbalancing:us-east-1:123456789012:listener/app/alb/1/2"
    error_message = "a private integration targets the ALB listener"
  }

  assert {
    condition     = length(aws_apigatewayv2_integration.alb) == 0 && length(aws_apigatewayv2_integration.alb_root) == 0
    error_message = "no integration may call a public ALB DNS"
  }

  assert {
    condition     = aws_vpc_security_group_egress_rule.vpc_link_to_alb[0].from_port == 80 && aws_vpc_security_group_egress_rule.vpc_link_to_alb[0].cidr_ipv4 == "10.11.0.0/16"
    error_message = "the VPC link only talks HTTP to the VPC"
  }
}

run "public_alb_without_vpc_link" {
  command = plan

  variables {
    alb_dns_name = "crowdflow-alb-1.us-east-1.elb.amazonaws.com"
  }

  assert {
    condition     = length(aws_apigatewayv2_vpc_link.this) == 0
    error_message = "no VPC link without vpc_link"
  }

  assert {
    condition     = aws_apigatewayv2_integration.alb[0].integration_uri == "http://crowdflow-alb-1.us-east-1.elb.amazonaws.com/{proxy}"
    error_message = "the public integration proxies to the ALB DNS"
  }
}

run "gateway_is_throttled_and_logged" {
  command = plan

  variables {
    alb_dns_name = "crowdflow-alb-1.us-east-1.elb.amazonaws.com"
  }

  assert {
    condition     = aws_apigatewayv2_stage.default.default_route_settings[0].throttling_rate_limit == 50
    error_message = "the entry point limits the request rate"
  }

  assert {
    condition     = length(aws_apigatewayv2_stage.default.access_log_settings) == 1
    error_message = "every request is written to the access log"
  }
}
