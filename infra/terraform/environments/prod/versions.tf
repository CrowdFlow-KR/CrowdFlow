terraform {
  required_version = ">= 1.9.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.4"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
    tls = {
      source  = "hashicorp/tls"
      version = "~> 4.0"
    }
  }

  # Local state, one file per workspace (terraform.tfstate.d/<account>). S3 backend: CF-72.
}

provider "aws" {
  region = var.region

  # Refuses to run if the pasted credentials belong to another lab account.
  allowed_account_ids = [var.aws_account_id]

  default_tags {
    tags = {
      Project     = "CrowdFlow"
      Environment = "prod"
      Account     = terraform.workspace
      LearnerLab  = local.account.lab
      ManagedBy   = "terraform"
    }
  }
}
