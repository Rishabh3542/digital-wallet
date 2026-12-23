# Publish Paise on GitHub from Windows

## 1. Prepare the folder

Install [Git for Windows](https://git-scm.com/download/win) with Git Credential Manager. Extract the ZIP. Open the folder containing README.md, pom.xml and the hidden .github directory in VS Code. Open Terminal → New Terminal and select PowerShell.

```powershell
git --version
Get-ChildItem -Force
git init -b main
git config user.name "YOUR NAME"
git config user.email "YOUR VERIFIED EMAIL OR GITHUB NOREPLY ADDRESS"
```

Replace both values before running the config commands. These settings apply only to this repository. The email is visible in commit history. You can copy your GitHub noreply address from [email settings](https://github.com/settings/emails).

## 2. Review and commit

```powershell
git add .
git status --short
git diff --cached --stat
git check-ignore .env
```

Expect .env.example and .github/workflows/verify.yml in the staged list. The local .env, passwords, personal data, cloud keys and database files must stay out. If .env appears in the staged list, use `git rm --cached -- .env` and check .gitignore before committing.

```powershell
git commit -m "Build Paise wallet with transactional transfers and retry protection"
```

## 3. Create an empty remote

Open [GitHub's new repository page](https://github.com/new). Choose your account, name it **digital-wallet** and select your preferred visibility. Leave README, .gitignore and license initialization unchecked. Create the empty repository.

Suggested description

> Java 21 wallet simulator with Spring Security, atomic PostgreSQL transfers, idempotent retries, Docker Compose and automated tests.

Suggested topics include java, spring-boot, spring-security, postgresql, docker-compose, transactions and github-actions.

## 4. Push

Replace YOUR-USERNAME with the account that owns the repository.

```powershell
git remote add origin https://github.com/YOUR-USERNAME/digital-wallet.git
git remote -v
git push -u origin main
```

Complete the Git Credential Manager browser sign-in if prompted. Never put a password or access token in your remote URL. Confirm the README, source and workflow appear on GitHub. In **Actions → Verify wallet**, inspect the latest run. A successful run provides the wallet-previews artifact. A push alone does not establish that tests passed.

## 5. Publish later changes

```powershell
git switch -c feature/receipt-search
# Edit the project and run tests before staging.
git add .
git diff --cached
git commit -m "Add receipt search"
git push -u origin feature/receipt-search
```

Open a pull request to main, inspect the diff and the test results, then merge if ready. Update the local branch with `git switch main` followed by `git pull --ff-only`.

## Common errors

| Message | What to do |
| --- | --- |
| Git is not recognized | Install Git, then restart VS Code. |
| Author identity unknown | Set your repository name and email as shown in step 1. |
| Remote origin already exists | Check `git remote -v`. Only if the URL is incorrect, run `git remote set-url origin https://github.com/YOUR-USERNAME/digital-wallet.git`. |
| Repository not found or permission denied | Check the owner, spelling, active GitHub account and write access. |
| Rejected, non-fast-forward | Inspect the existing remote commits. For a new project, use a genuinely empty repository or clone the existing one into a separate directory and copy your files there after checking conflicts. Avoid force-pushing. |
| A real secret was committed | Revoke or rotate it immediately. Removing the latest copy leaves earlier commits intact. Follow GitHub's sensitive-data removal guide. |

[GitHub local project guide](https://docs.github.com/en/migrations/importing-source-code/using-the-command-line-to-import-source-code/adding-locally-hosted-code-to-github) · [Credential manager](https://docs.github.com/en/get-started/git-basics/caching-your-github-credentials-in-git) · [Sensitive data removal](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
