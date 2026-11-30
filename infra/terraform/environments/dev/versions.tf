terraform {
  required_version = ">= 1.9.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }

  # Estado local por ahora. Para compartirlo con el equipo, pasar a un backend S3 (bootstrap/).
}

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project     = "CrowdFlow"
      Environment = "dev"
      ManagedBy   = "terraform"
    }
  }
}
