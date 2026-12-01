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
  default     = "admin@crowdflow.qa"
}

variable "cors_allowed_origins" {
  description = "Origins of the web, desktop and mobile apps allowed to call the APIs"
  type        = list(string)
  default     = ["http://localhost:5173", "http://localhost:4173", "app://crowdflow", "https://localhost", "capacitor://localhost"]
}

variable "venue_database" {
  description = <<-EOT
    Supabase database of venue. Use the "Session pooler" connection of the project (IPv4):
    jdbc_url = "jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres", username = "postgres.<project-ref>".
    Leave null to deploy everything except venue.
  EOT
  type = object({
    jdbc_url = string
    username = string
    password = string
  })
  default   = null
  sensitive = true
}
