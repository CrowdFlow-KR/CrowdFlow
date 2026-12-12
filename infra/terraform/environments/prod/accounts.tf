# One AWS Academy Learner Lab account per Terraform workspace (CF-71).
# Run everything through ../../tf.sh, which picks the workspace and the credentials file.
# CIDRs never overlap with QA or between accounts, so they can be peered later if needed.
locals {
  accounts = {
    prod-1 = { lab = "194562", hub_cidr = "10.40.0.0/16", spoke_cidr = "10.41.0.0/16" }
    prod-2 = { lab = "194564", hub_cidr = "10.50.0.0/16", spoke_cidr = "10.51.0.0/16" }
    prod-3 = { lab = "194568", hub_cidr = "10.60.0.0/16", spoke_cidr = "10.61.0.0/16" }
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
    error_message = "Workspace ${terraform.workspace} is not a prod lab account. Run Terraform through ./tf.sh <account>."
  }
}
