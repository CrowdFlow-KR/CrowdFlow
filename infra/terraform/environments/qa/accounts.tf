# One AWS Academy Learner Lab account per Terraform workspace (CF-71).
# Run everything through ../../tf.sh, which picks the workspace and the credentials file.
# CIDRs never overlap between accounts, so they can be peered later if needed.
locals {
  accounts = {
    qa-1 = { lab = "194557", hub_cidr = "10.10.0.0/16", spoke_cidr = "10.11.0.0/16" }
    qa-2 = { lab = "194560", hub_cidr = "10.20.0.0/16", spoke_cidr = "10.21.0.0/16" }
    qa-3 = { lab = "194561", hub_cidr = "10.30.0.0/16", spoke_cidr = "10.31.0.0/16" }
  }

  # The "default" workspace only exists for `terraform validate` and `terraform test` in CI.
  # It can never deploy: the provider requires the account ID that tf.sh sets per account.
  account = lookup(local.accounts, terraform.workspace, {
    lab = "none", hub_cidr = "10.250.0.0/16", spoke_cidr = "10.251.0.0/16"
  })
  name = "crowdflow-${terraform.workspace}"
}

check "known_account" {
  assert {
    condition     = contains(keys(local.accounts), terraform.workspace)
    error_message = "Workspace ${terraform.workspace} is not a lab account. Run Terraform through ./tf.sh <account>."
  }
}
