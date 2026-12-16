variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "vpc_cidr" {
  type = string
}

variable "subnet_ids" {
  description = "Private subnets that get an endpoint network interface. One subnet is enough in QA (cheaper); Prod uses one per AZ"
  type        = list(string)
}

variable "route_table_ids" {
  description = "Route tables of the private subnets (S3 gateway endpoint)"
  type        = list(string)
}

variable "interface_services" {
  description = "AWS services reached through an interface endpoint"
  type        = list(string)
  default     = ["ecr.api", "ecr.dkr", "logs", "secretsmanager"]
}

variable "region" {
  type    = string
  default = "us-east-1"
}
