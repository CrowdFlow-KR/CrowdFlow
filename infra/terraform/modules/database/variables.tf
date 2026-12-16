variable "name" {
  description = "Prefix for resource names"
  type        = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private subnets in at least two availability zones"
  type        = list(string)
}

variable "allowed_security_group_ids" {
  description = "Security groups allowed to connect, keyed by a label (e.g. { ecs = sg-... })"
  type        = map(string)
  default     = {}
}

variable "allowed_cidrs" {
  description = "Networks allowed to connect, keyed by a label (e.g. { bastion = \"10.0.0.0/16\" })"
  type        = map(string)
  default     = {}
}

variable "database_name" {
  description = "Database created with the instance"
  type        = string
}

variable "username" {
  type    = string
  default = "crowdflow"
}

variable "engine_version" {
  type    = string
  default = "16"
}

variable "instance_class" {
  type    = string
  default = "db.t3.micro"
}

variable "allocated_storage" {
  description = "GiB"
  type        = number
  default     = 20
}

variable "multi_az" {
  description = "Standby in a second AZ (Prod). QA runs single-AZ to save credit"
  type        = bool
  default     = false
}

variable "backup_retention_days" {
  description = "Automated backups (requirement 24)"
  type        = number
  default     = 1
}

variable "deletion_protection" {
  description = "Prod: true (keeps a final snapshot). QA: false so the lab can be torn down"
  type        = bool
  default     = false
}
