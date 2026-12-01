variable "region" {
  type    = string
  default = "us-east-1"
}

variable "aws_account_id" {
  description = "12-digit AWS account ID the credentials must belong to. Set as TF_VAR_aws_account_id in accounts/<account>.env"
  type        = string
  default     = ""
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

variable "image_tag" {
  description = "Tag of the service images in ECR (the git commit SHA pushed by push-images.sh or release.yml)"
  type        = string
  default     = "latest-build"
}

variable "admin_email" {
  description = "Email of the first Super Admin created by auth (its password is generated and kept in Secrets Manager)"
  type        = string
  default     = "admin@crowdflow.prod"
}

variable "cors_allowed_origins" {
  description = "Origins of the web, desktop and mobile apps allowed to call the APIs"
  type        = list(string)
  default     = ["http://localhost:5173", "http://localhost:4173", "app://crowdflow", "https://localhost", "capacitor://localhost"]
}


variable "web_image_tag" {
  description = "Tag of crowdflow/web in ECR (built from apps/web by push-images.sh)"
  type        = string
  default     = "latest-build"
}

# --- Prod hardening (requirements: high availability and automatic database backups) ---
variable "service_desired_count" {
  description = "Tasks per microservice. Two tasks spread over two AZs keep the API up if one fails"
  type        = number
  default     = 2
}

variable "service_spot" {
  description = "Run the microservices on Fargate Spot. Prod uses on-demand so tasks are not reclaimed"
  type        = bool
  default     = false
}

variable "db_multi_az" {
  description = "RDS standby in a second AZ"
  type        = bool
  default     = true
}

variable "db_backup_retention_days" {
  description = "Days of automated RDS backups"
  type        = number
  default     = 7
}

variable "deletion_protection" {
  description = "Protects the databases (final snapshot) and keeps deleted secrets for 7 days. Set false only to tear down a lab"
  type        = bool
  default     = true
}
