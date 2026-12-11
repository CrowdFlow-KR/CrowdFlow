# Terraform state backend

Each Learner Lab account keeps its Terraform state in its own S3 bucket, `crowdflow-tfstate-<account id>`,
with a DynamoDB table, `crowdflow-tfstate-lock`, that stops two applies from running at the same time.
The bucket is versioned, encrypted, blocks public access and only accepts HTTPS. `.tfstate` files are never
committed (`.gitignore`).

The backend is a CloudFormation stack (`state-backend.yml`), not Terraform: it has to exist before Terraform
can store any state, and the lab denies `s3:GetBucketObjectLockConfiguration`, which the Terraform S3 bucket
resource always reads.

| Step | Command (from `infra/terraform`) |
|---|---|
| Create the backend (once per account, idempotent) | `./bootstrap/bootstrap.sh qa-2` |
| Move an existing local state into S3 (once) | `./tf.sh qa-2 migrate-state` |
| Use Terraform as usual | `./tf.sh qa-2 plan` |

`tf.sh` and the deploy workflow make the same decision: **if the bucket exists**, Terraform initialises
against it and applies incrementally; **if it does not**, they create it first (bootstrap) and then
initialise. The state of each account lives at `env:/<account>/<environment>/terraform.tfstate` in its bucket.
