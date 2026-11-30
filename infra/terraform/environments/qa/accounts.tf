# One AWS Academy Learner Lab account per Terraform workspace (CF-71).
# Run everything through ../../tf.sh, which picks the workspace and the credentials file.
# CIDRs never overlap between accounts, so they can be peered later if needed.
locals {
  accounts = {
    # Legacy single-account stack from the first QA deploy (lab 194557, now the shared account).
    # Only kept so it can be destroyed; remove this entry once it is gone.
    default = { lab = "194557", hub_cidr = "10.0.0.0/16", spoke_cidr = "10.1.0.0/16" }

    qa-1 = { lab = "194559", hub_cidr = "10.10.0.0/16", spoke_cidr = "10.11.0.0/16" }
    qa-2 = { lab = "194560", hub_cidr = "10.20.0.0/16", spoke_cidr = "10.21.0.0/16" }
    qa-3 = { lab = "194561", hub_cidr = "10.30.0.0/16", spoke_cidr = "10.31.0.0/16" }
  }

  account = local.accounts[terraform.workspace]
  name    = "crowdflow-${terraform.workspace}"
}
