# terraform init -backend=false && terraform test   (providers mocked: no AWS credentials needed)

mock_provider "aws" {}

variables {
  name              = "crowdflow-test-hub"
  vpc_id            = "vpc-hub"
  subnet_id         = "subnet-public"
  key_name          = "vockey"
  ssh_allowed_cidrs = ["203.0.113.10/32"]
}

run "bastion_has_a_fixed_elastic_ip" {
  command = plan

  assert {
    condition     = aws_eip.this[0].domain == "vpc"
    error_message = "the bastion needs an Elastic IP so firewalls can whitelist it"
  }
}

run "qa_bastion_has_no_elastic_ip" {
  command = plan

  variables {
    elastic_ip = false
  }

  assert {
    condition     = length(aws_eip.this) == 0
    error_message = "QA keeps the instance's public IP: no Elastic IP"
  }
}

run "only_ssh_from_allowed_networks" {
  command = plan

  assert {
    condition     = length(aws_security_group.this.ingress) == 1 && one(aws_security_group.this.ingress).from_port == 22 && one(aws_security_group.this.ingress).cidr_blocks == tolist(["203.0.113.10/32"])
    error_message = "the bastion only accepts SSH from the allowed admin networks"
  }
}

run "hardened_instance" {
  command = plan

  assert {
    condition     = aws_instance.this.metadata_options[0].http_tokens == "required"
    error_message = "IMDSv2 only"
  }

  assert {
    condition     = aws_instance.this.root_block_device[0].encrypted == true
    error_message = "the root volume must be encrypted"
  }
}
