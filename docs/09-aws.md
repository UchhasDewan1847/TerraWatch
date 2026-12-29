# Phase 8b: GitHub and AWS

**Goal:** a push to `main` is tested and then installed on a server.

**Skills:** GitHub Actions, Terraform, EC2, ECR, S3, IAM, Systems Manager, deploying without stored passwords.

> **Not yet proven.** Nothing has been created in AWS, and the pipeline has not run on GitHub, because both need your accounts. We tested as much as possible on this Mac. Section 6 says what that covers. Expect a small surprise or two on the first run.

## 1. Set it up

**Costs.** About **$35 to $40 per month** in Frankfurt while the server exists, also when nobody uses it. Check the current prices in the [AWS calculator](https://calculator.aws).

| Part | About, per month |
|---|---|
| Server, t4g.medium | $28 to $31 (sources differ) |
| Public IP address | $3.65 |
| Disk 30 GB, images, backups | $3 to $5 (estimate) |

New AWS accounts can get up to $200 in credits. The free plan does not allow this type of server, so you need the paid plan. The credits still count there. An email warns you at half of the budget of $40, but **AWS does not stop by itself**. Section 7 shows how to remove everything.

**Step 1: GitHub.** Create an empty repository, push the project to `main`, and watch the *Actions* page. Without AWS, the pipeline only runs the tests, and that costs nothing. Continue when they are green.

The deployment permission is tied to the IDs of the repository, so find them. For a public repository:

```bash
curl -s https://api.github.com/repos/OWNER/REPOSITORY | grep '"id"'
```

The first number belongs to the repository, the second to the owner. For a private one, install `gh` and use `gh api repos/OWNER/REPOSITORY`.

**Step 2: AWS account.** Create one, turn on two-factor sign-in for the root user, and create a separate administrator for daily work. Install the tools:

```bash
brew tap hashicorp/tap
brew install awscli hashicorp/tap/terraform
brew install --cask session-manager-plugin
```

Sign in with that administrator (`aws login`, choose the region `eu-central-1`), and check with `aws sts get-caller-identity`.

**Step 3: create the server.**

```bash
cd infra/aws
cp terraform.tfvars.example terraform.tfvars   # fill in your email and the IDs
eval "$(aws configure export-credentials --format env)"
terraform init
terraform plan       # shows what would be created. Costs nothing
terraform apply      # from here on it costs money
```

Terraform remembers what it created in `terraform.tfstate`. Keep this file safe. It is not in git, because it contains details of your account.

**Step 4: connect them.** Copy the five values of `terraform output github_variables` to GitHub: *Settings, Secrets and variables, Actions, Variables*. They are not secret. Then push any change to `main`. This time, *images* and *deploy* run too.

**Step 5: sign in.** `terraform output website` shows the address. The operator is the email address from step 3, with a password that the server created:

```bash
aws ssm start-session --target SERVER-ID
sudo grep PLATFORM_ADMIN_PASSWORD /opt/terrawatch/secrets.env
```

**Everyday work on the server**

| You want to | How |
|---|---|
| A terminal | `aws ssm start-session --target SERVER-ID` |
| Grafana on your computer | `aws ssm start-session --target SERVER-ID --document-name AWS-StartPortForwardingSession --parameters portNumber=3000,localPortNumber=3000`, then <http://localhost:3000>. The password is `GRAFANA_PASSWORD` in `secrets.env` |
| The captured emails | The same with port 8025 |
| Install an older version | In a terminal on the server: `sudo -i`, then `/opt/terrawatch/releases/VERSION/infra/server/deploy.sh VERSION` |
| Restore a backup | `/opt/terrawatch/releases/VERSION/infra/server/restore.sh /opt/terrawatch/backups/FILE` |
| Turn on Claude | `aws ssm put-parameter --type SecureString --name /terrawatch/ANTHROPIC_API_KEY --value ...`, then deploy again |

**Real emails.** Until you set a mail server, emails only reach Mailpit on the server, and **nobody gets a heat alert by email**. Add `MAIL_HOST`, `MAIL_PORT`, `MAIL_AUTH` (`true`), `MAIL_USERNAME`, `MAIL_PASSWORD` and `MAIL_FROM` in the same way as the key for Claude. Alertmanager has its own mail settings in `infra/monitoring`.

## 2. What we built

```text
push to main
   |
   v
GitHub Actions: tests, side by side
   |  all passed, and AWS is connected
   v
build 8 images --> scan --> ECR (images), S3 (release files)
   |
   v
Systems Manager --> server: deploy.sh
                       backup --> new version --> works? --> done
                                                    no --> old version, pipeline fails
```

## 3. Ideas explained

**Infrastructure as code.** Terraform compares the files with what exists, and changes the difference. You can review a server like code, and create or remove it with one command.

**No stored AWS password.** GitHub gives each run a signed token that says "main branch of this repository". AWS checks the signature and hands out permissions for one hour. There is no key that could leak.

**As few permissions as possible.** GitHub may upload images and release files, and start one fixed script on one server. The server may add backups but not delete them. Neither can someone who breaks into it.

**Same image everywhere.** A version is built once and never changes. Going back really means the same program as before.

## 4. Decisions

**Why one server?** It is the cheapest way to run all parts, and you see everything yourself. The price is a single point of failure.

| Instead of | A larger system would use | Costs more because |
|---|---|---|
| Compose on EC2 | ECS or EKS | EKS alone is $0.10 per hour, about $73 per month, before any server |
| PostgreSQL in a container | RDS | A server of its own, but with backups to any minute |
| RabbitMQ, Kafka, Redis in containers | Amazon MQ, MSK, ElastiCache | Each is a separate managed service |
| Caddy | Load balancer and Certificate Manager | A fixed price per hour |

**Why no SSH?** Systems Manager needs no open port and no keys, and records who signed in.

**Why ARM?** It costs less than the same size with an Intel processor, and this Mac has the same kind, so the images we tested here are of the same kind.

**Why no private network?** It would need a NAT gateway, which costs more than the server. A firewall leaves only ports 80 and 443 open.

## 5. Reading order

| Step | File | What to look for |
|---|---|---|
| 1 | `.github/workflows/pipeline.yml` | What runs side by side, and what waits |
| 2 | `infra/aws/server.tf`, `first-start.sh` | From nothing to a server |
| 3 | `infra/aws/permissions.tf` | Who may do what |
| 4 | `infra/aws/network.tf`, `storage.tf`, `costs.tf` | The rest |
| 5 | `infra/aws/tests/plan.tftest.hcl` | Testing without an account |
| 6 | `infra/server/deploy-from-github.sh` | Starting and waiting |

## 6. What is tested, and what is not

| Part | Tested here | Still open |
|---|---|---|
| Terraform | Valid, and applied to a simulated AWS | Real AWS, including the permissions |
| First start of the server | In an Amazon Linux container: Docker and Compose install, settings are written | Swap, services and the backup timer, which need a real machine |
| Install, go back, back up, restore | Fully, on this Mac with a local image store | Copy to S3 |
| Pipeline file | Checked with `actionlint`, and its test commands run here | A real run on GitHub |
| Waiting for the server | With a stand-in for the `aws` command: success, failure, timeout | Systems Manager itself |
| HTTPS | Not possible here | A certificate for the real address |

If HTTPS fails with the free `sslip.io` address, the reason may be a limit that many people share there. A domain of your own (`domain` in `terraform.tfvars`) avoids that.

## 7. Remove everything

This deletes the server **with all its data**, and the backups. Copy what you need first.

```bash
cd infra/aws
aws s3 rm "s3://$(terraform output -raw bucket)" --recursive
terraform destroy
```

Also delete parameters that you added below `/terrawatch/`. The next day, check in the *Billing* page that costs have stopped.

## 8. Known gaps

| Gap | Plan |
|---|---|
| The first real run is still to come | You, with the steps in section 1. I can help with every message you get |
| All images are built for every change, also when only the website changed | Accepted. It is simple, and a version is always complete |
| `terraform.tfstate` is only on your computer | With a team, keep it in S3 |
| A new server starts empty | Install the version, copy a backup from S3, and run `restore.sh` |

## 9. Interview questions

1. What happens between a push and the new version?
2. How does a pipeline get access to AWS without a stored key?
3. What is the Terraform state, and why does it matter?
4. What is the difference between a role and a user in IAM?
5. How would you make this system highly available?
6. How do you keep cloud costs under control?

<details>
<summary>Short answers</summary>

1. Tests, build, scan, upload, backup, start, check through the front door. If the check fails, the old version returns and the pipeline is red.
2. With OpenID Connect. GitHub signs a token for the run, AWS checks who it belongs to, and gives out a role for a short time. The condition must name the exact repository and branch.
3. The list of what Terraform created. Without it, Terraform would create everything again. It can contain secrets, and two people must not change it at the same time.
4. A user is a person or program with lasting credentials. A role is a set of permissions that someone trusted takes on for a short time.
5. Two servers or more in different zones behind a load balancer, managed databases with a standby, and no data on the servers themselves.
6. A budget with warnings, labels on everything, removing what is not used, and creating it with code, so removing is easy.

</details>

## 10. Practise

1. **Read a plan.** Change `instance_type` and run `terraform plan`. Does it change the server or replace it? What would happen to the data?
2. **Try to break in.** Change `github_subject` to end with `*` and run `terraform test`. What stops you, and what could happen without it?
3. **Break a release.** On a branch, make a test fail, and open a pull request. Which jobs run, and which do not?
