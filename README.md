# CloudCraft: AI-Driven Infrastructure Provisioning

A full-stack platform that turns a natural-language infrastructure request into Terraform code using the Gemini API, then validates it before deployment.

## Features

- Generate Terraform code from a plain-text infrastructure request (Gemini 2.5 Flash)
- Automated security validation of the generated code (tflint, Checkov)
- Architecture analysis and cost estimate for each request
- JWT authentication (register / login) with protected routes
- Request history and dashboard

## Tech Stack

| Layer | Technologies |
|-------|--------------|
| Backend | Java, Spring Boot, Spring Security, JWT, Gradle |
| Database | PostgreSQL, Flyway migrations |
| Frontend | Angular, TypeScript |
| AI | Google Gemini API |
| IaC security | Terraform, tflint, Checkov |

## Project Structure

```
backend/                       Spring Boot REST API
cloudcraft-dashboard/frontend/ Angular web application
```

## Getting Started

### Prerequisites

Java 17+, Node.js and npm, PostgreSQL, and a Gemini API key.

### Configuration

Secrets are read from environment variables and are never stored in the repository:

| Variable | Description |
|----------|-------------|
| `DB_PASSWORD` | PostgreSQL password |
| `GEMINI_API_KEY` | Your Gemini API key |
| `JWT_SECRET` | Random string of at least 32 characters |

Create a PostgreSQL database named `iac_platform`. The schema is created by Flyway on startup.

### Run the backend

```
cd backend
./gradlew bootRun
```

The API starts on `http://localhost:8081`.

### Run the frontend

```
cd cloudcraft-dashboard/frontend
npm install
ng serve
```

Open `http://localhost:4200`.

## Security Notes

- No credentials in source control (environment variables only)
- Passwords are hashed with Spring Security's `PasswordEncoder`
- Generated infrastructure code is scanned before deployment

## Author

Manar Atallah, cybersecurity engineering student at ESPRIT
