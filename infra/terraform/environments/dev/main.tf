locals {
  name = "crowdflow-dev"
}

module "network" {
  source = "../../modules/network"
  name   = local.name
}

module "ec2" {
  source = "../../modules/ec2"

  name                 = local.name
  vpc_id               = module.network.vpc_id
  subnet_id            = module.network.public_subnet_id
  instance_type        = var.instance_type
  key_name             = var.key_name
  iam_instance_profile = var.iam_instance_profile
  ssh_allowed_cidrs    = var.ssh_allowed_cidrs
  app_ports            = var.app_ports
}
