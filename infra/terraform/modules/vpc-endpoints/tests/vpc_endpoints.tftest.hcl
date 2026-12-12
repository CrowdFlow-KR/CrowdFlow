# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {}

variables {
  name            = "crowdflow-test"
  vpc_id          = "vpc-123"
  vpc_cidr        = "10.11.0.0/16"
  subnet_ids      = ["subnet-private-a"]
  route_table_ids = ["rtb-private"]
}

run "private_tasks_reach_ecr_logs_and_secrets" {
  command = plan

  assert {
    condition     = toset(keys(aws_vpc_endpoint.interface)) == toset(["ecr.api", "ecr.dkr", "logs", "secretsmanager"])
    error_message = "a task without internet access needs ECR, CloudWatch Logs and Secrets Manager endpoints"
  }

  assert {
    condition     = alltrue([for endpoint in aws_vpc_endpoint.interface : endpoint.private_dns_enabled])
    error_message = "private DNS lets the default AWS hostnames resolve to the endpoints"
  }

  assert {
    condition     = aws_vpc_endpoint.s3.vpc_endpoint_type == "Gateway" && aws_vpc_endpoint.s3.route_table_ids == toset(["rtb-private"])
    error_message = "image layers come from S3 through a gateway endpoint on the private route table"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.https.from_port == 443 && aws_vpc_security_group_ingress_rule.https.cidr_ipv4 == "10.11.0.0/16"
    error_message = "the endpoints only accept HTTPS from the VPC"
  }
}
