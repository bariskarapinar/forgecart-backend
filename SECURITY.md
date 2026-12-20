# Security Policy

## Supported versions

Only the latest version on the default branch is currently supported.

## Reporting a vulnerability

Please do not report security vulnerabilities in public issues. Contact the repository maintainer privately through the security contact configured in the GitHub repository settings. Include reproduction steps, impact and any relevant logs with secrets removed.

Do not include real customer data, passwords, access tokens or production credentials in a report.

## Deployment reminders

- Replace all local secrets before deployment.
- Use HTTPS and a managed secret store.
- Restrict database access to the application network.
- Review authentication, authorization and rate limiting before public exposure.
