# Private AWS demonstration on EC2

This optional walkthrough runs the Docker Compose project on one Ubuntu EC2 instance and forwards the app through AWS Systems Manager Session Manager. It creates no public wallet endpoint. The database stays in Docker on the same VM. No AWS resources are created by cloning the repository or running GitHub Actions.

**Cost warning** — EC2, EBS volumes, public IPv4 addresses, data transfer and any NAT or endpoint services can incur charges. Review the [AWS pricing calculator](https://calculator.aws/) and your budget before launching. Delete unused resources when the demo is finished.

## 1. Prepare a managed instance

1. Choose an AWS Region. Launch an Ubuntu Server 24.04 LTS x86-64 EC2 instance. For this demo, start with about 4 GB of memory and 20 GB of encrypted storage to accommodate the Maven build. Require IMDSv2.
2. Attach an EC2 instance role with the permissions required by Systems Manager, such as AmazonSSMManagedInstanceCore. Give your operator identity only the required session permissions for the chosen instance and session document.
3. Use a security group with no inbound rules. Allow the necessary outbound connections for Systems Manager, Ubuntu packages, GitHub, container images and Maven downloads. A private subnet needs an appropriate egress route. Do not expose ports 22, 5432 or 8080.
4. Follow the [Session Manager setup guide](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-getting-started.html). Confirm the SSM Agent is running, the node appears online and the console can start a session. On your own computer, configure AWS CLI credentials using your usual AWS sign-in and install the [Session Manager plugin](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-install-plugin.html).

## 2. Start the project

In the EC2 console, select the instance and choose Connect → Session Manager. In that terminal, install Docker Engine and the Compose plugin using the [Ubuntu Docker guide](https://docs.docker.com/engine/install/ubuntu/). Install Git and OpenSSL if necessary.

For a public repository, replace YOUR-USERNAME below. For a private repository, transfer the reviewed source through an approved private channel or authenticate with a repository-scoped read-only deploy key. Do not paste tokens into clone URLs.

```bash
cd "$HOME"
sudo apt-get update
sudo apt-get install -y git openssl
sudo docker compose version
git clone https://github.com/YOUR-USERNAME/digital-wallet.git
cd digital-wallet
umask 077
test -f .env || printf 'DB_PASSWORD=%s\n' "$(openssl rand -hex 32)" > .env
sudo docker compose up --build -d
sudo docker compose ps
sudo docker compose logs --tail 60 app
```

Compose publishes the app only on 127.0.0.1 of that instance. Wait for startup. Never copy your local .env, AWS credentials or personal data into Git.

## 3. Forward a local port

On your own Windows computer, replace the instance ID and region. Run this command in PowerShell and leave it running.

```powershell
aws ssm start-session --region ap-south-1 --target i-REPLACE_ME --document-name AWS-StartPortForwardingSession --parameters "portNumber=8080,localPortNumber=18080"
```

Open [the private demo](http://localhost:18080) while the tunnel is open. The remote app runs on port 8080 and your local browser uses 18080. Check the [AWS port forwarding instructions](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-sessions-start.html) if the plugin or region is incorrect.

## 4. Clean up

Stop the local forwarding command with Ctrl+C. In the remote project directory, run `sudo docker compose down` to preserve the volume. If the demo data is disposable and you intend to erase it, use `sudo docker compose down --volumes` instead. Terminate the demo instance after saving anything you need. Review retained volumes, public addresses, snapshots, NAT gateways and other billable resources.

## Deployment limits

This is a private teaching environment. It uses a local environment file, the PostgreSQL image's bootstrap role and local session storage. For an internet-facing system, review least-privilege database access, managed secrets, TLS and secure cookies, rate limits, audit logging, backups, monitoring and independent security testing first. The app has no real payment integrations.
