variable "name" {
  type = string
}

variable "vpc_id" {
  description = "Hub VPC"
  type        = string
}

variable "subnet_id" {
  description = "Public subnet of the hub VPC"
  type        = string
}

variable "key_name" {
  description = "Existing AWS key pair (in Learner Lab: vockey)"
  type        = string
}

variable "instance_type" {
  type    = string
  default = "t3.micro"
}

variable "ssh_allowed_cidrs" {
  description = "Networks allowed to SSH into the bastion"
  type        = list(string)
}

variable "elastic_ip" {
  description = "Attach an Elastic IP (Prod). QA uses the instance's public IP"
  type        = bool
  default     = true
}
