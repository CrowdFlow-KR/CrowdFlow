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
  }

  # Local state for now. To share it with the team, move to an S3 backend (bootstrap/).
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project     = "CrowdFlow"
      Environment = "qa"
      ManagedBy   = "terraform"
    }
  }
}
