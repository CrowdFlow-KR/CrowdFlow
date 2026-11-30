variable "name" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_id" {
  type = string
}

variable "instance_type" {
  type    = string
  default = "t3.micro"
}

variable "key_name" {
  description = "Existing AWS key pair (in Learner Lab: vockey)"
  type        = string
}

variable "iam_instance_profile" {
  description = "Instance profile (in Learner Lab: LabInstanceProfile). null = none"
  type        = string
  default     = null
}

variable "volume_size" {
  type    = number
  default = 20
}

variable "ssh_allowed_cidrs" {
  type    = list(string)
  default = ["0.0.0.0/0"]
}

variable "app_ports" {
  description = "Extra ports open to the public"
  type        = list(number)
  default     = []
}
