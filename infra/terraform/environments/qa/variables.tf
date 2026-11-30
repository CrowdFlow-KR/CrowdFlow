variable "region" {
  type    = string
  default = "us-east-1"
}

variable "hub_vpc_cidr" {
  description = "Hub VPC (shared services, bastion)"
  type        = string
  default     = "10.0.0.0/16"
}

variable "qa_vpc_cidr" {
  description = "QA spoke VPC"
  type        = string
  default     = "10.1.0.0/16"
}

variable "instance_type" {
  type    = string
  default = "t3.micro"
}

variable "key_name" {
  type    = string
  default = "vockey"
}

variable "iam_instance_profile" {
  type    = string
  default = "LabInstanceProfile"
}

variable "ssh_allowed_cidrs" {
  description = "Networks allowed to SSH into the bastion. Prefer only yours, e.g. [\"x.x.x.x/32\"]"
  type        = list(string)
  default     = ["0.0.0.0/0"]
}
