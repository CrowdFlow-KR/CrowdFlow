# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {
  mock_resource "aws_db_instance" {
    defaults = { address = "crowdflow-test-auth-db.example.us-east-1.rds.amazonaws.com", port = 5432 }
  }
  mock_resource "aws_secretsmanager_secret" {
    defaults = { arn = "arn:aws:secretsmanager:us-east-1:123456789012:secret:mock" }
  }
}
mock_provider "random" {}

variables {
  name                       = "crowdflow-test-auth"
  vpc_id                     = "vpc-123"
  subnet_ids                 = ["subnet-a", "subnet-b"]
  database_name              = "auth"
  allowed_security_group_ids = { ecs = "sg-ecs" }
  allowed_cidrs              = { bastion = "10.10.0.0/16" }
}

run "database_is_private_encrypted_and_backed_up" {
  command = plan

  assert {
    condition     = aws_db_instance.this.publicly_accessible == false
    error_message = "RDS must never be public"
  }

  assert {
    condition     = aws_db_instance.this.storage_encrypted == true
    error_message = "RDS storage must be encrypted at rest"
  }

  assert {
    condition     = aws_db_instance.this.backup_retention_period >= 1
    error_message = "automated backups are required (requirement 24)"
  }

  assert {
    condition     = aws_db_instance.this.db_name == "auth"
    error_message = "the service database must be created with the instance"
  }
}

run "only_allowed_sources_reach_postgres" {
  command = plan

  assert {
    condition     = length(aws_vpc_security_group_ingress_rule.from_security_groups) == 1 && aws_vpc_security_group_ingress_rule.from_security_groups["ecs"].from_port == 5432
    error_message = "only the ECS tasks security group may reach PostgreSQL"
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.from_cidrs["bastion"].cidr_ipv4 == "10.10.0.0/16"
    error_message = "admins come through the bastion network only"
  }
}

run "qa_can_be_torn_down_prod_keeps_a_snapshot" {
  command = plan

  assert {
    condition     = aws_db_instance.this.skip_final_snapshot == true && aws_secretsmanager_secret.master.recovery_window_in_days == 0
    error_message = "QA (no deletion protection) must be destroyable at the end of a lab session"
  }
}

run "prod_settings" {
  command = plan

  variables {
    deletion_protection = true
    multi_az            = true
  }

  assert {
    condition     = aws_db_instance.this.skip_final_snapshot == false && aws_db_instance.this.multi_az == true
    error_message = "Prod keeps a final snapshot and a standby in a second AZ"
  }
}

run "jdbc_url_points_to_the_service_database" {
  # apply with mocked providers creates nothing real; it makes the address known.
  command = apply

  assert {
    condition     = output.jdbc_url == "jdbc:postgresql://crowdflow-test-auth-db.example.us-east-1.rds.amazonaws.com:5432/auth"
    error_message = "the JDBC URL must point to the database of the service"
  }

  assert {
    condition     = jsondecode(aws_secretsmanager_secret_version.master.secret_string).password == random_password.master.result
    error_message = "the secret holds the generated master password"
  }
}
