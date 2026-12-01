variable "name" {
  description = "Prefix for resource names"
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private subnets, one per broker AZ (broker_count must be a multiple of their number)"
  type        = list(string)
}

variable "allowed_security_group_ids" {
  description = "Client security groups, keyed by a label"
  type        = map(string)
}

variable "kafka_version" {
  type    = string
  default = "3.6.0"
}

variable "broker_count" {
  type    = number
  default = 2
}

variable "instance_type" {
  description = "Smallest MSK broker; Prod should use kafka.m5.large or larger"
  type        = string
  default     = "kafka.t3.small"
}

variable "volume_size" {
  description = "GiB per broker"
  type        = number
  default     = 10
}

variable "retention_hours" {
  type    = number
  default = 72
}

variable "client_broker_encryption" {
  description = "PLAINTEXT inside the VPC for QA; TLS for Prod"
  type        = string
  default     = "PLAINTEXT"

  validation {
    condition     = contains(["PLAINTEXT", "TLS", "TLS_PLAINTEXT"], var.client_broker_encryption)
    error_message = "client_broker_encryption must be PLAINTEXT, TLS or TLS_PLAINTEXT."
  }
}
