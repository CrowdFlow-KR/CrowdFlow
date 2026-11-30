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
  description = "Key pair existente en AWS (en Learner Lab: vockey)"
  type        = string
}

variable "iam_instance_profile" {
  description = "Instance profile (en Learner Lab: LabInstanceProfile). null = ninguno"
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
  description = "Puertos extra abiertos al publico"
  type        = list(number)
  default     = []
}
