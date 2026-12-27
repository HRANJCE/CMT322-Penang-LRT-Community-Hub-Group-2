# Penang LRT Community Hub

**CMT322 — Web Engineering & Technologies | Group 2**  
Universiti Sains Malaysia (USM) · Academic Session 2026/2027, Semester 1

Team members:He ruijie,Li wenwei,Guo yifan,Li zhe

## Project overview

Penang LRT Community Hub is a full-stack web application designed to support communication and community engagement around the Penang Mutiara Line LRT project. It connects residents, event participants, project staff and administrators through a single multilingual platform.

Residents can follow construction updates, explore LRT stations, submit community feedback and participate in public events. Staff and administrators can manage feedback, attendance, event logistics, announcements and operational statistics.

Developed as an academic project, the application is not an official Penang LRT service.

## Key features

| Module | Functionality |
| --- | --- |
| Public portal | LRT station information, route maps, construction updates and announcements |
| Community feedback | Submit feedback with location and attachments, view submission history, and track responses |
| Event management | Publish events, manage registration capacity and provide participants with personal QR-code passes |
| Attendance management | Verify QR passes, record check-ins and review attendance records |
| Event logistics | Manage event-related committee tasks and logistics |
| Analytics and reporting | View event statistics and export reports in CSV and PDF formats |
| Multilingual support | English, Simplified Chinese and Malay interface; translation workflows for supported dynamic content |
| Account management | Registration, login, profile management, email-based password recovery and notifications |
| Administration | Staff and administrator management, role-based access and audit logs |

## User roles

| Role | Main responsibilities |
| --- | --- |
| Guest | Browse public information, events, maps and construction updates |
| Community user | Manage a personal profile, submit feedback, register for events and access personal event passes |
| Staff | Handle community feedback, event attendance and logistics through the management portal |
| Administrator | Manage events, construction information, announcements, staff accounts and administrative records |

## Technology stack

| Layer | Technologies |
| --- | --- |
| Frontend | Vue 3, Vite, Vue Router, Element Plus, Axios |
| Backend | Java 21, Spring Boot 3.3.1, REST APIs, MyBatis, Maven |
| Database | MySQL 8.4 (container deployment) |
| Authentication | JWT, server-side session management and BCrypt password hashing |
| QR codes | qrcode-generator, jsQR |
| Reports | CSV and Apache PDFBox |
| Infrastructure | Docker Compose, Nginx, Ubuntu and Alibaba Cloud ECS |

## System architecture

```mermaid
flowchart TD
    U[Users and staff] --> W[Nginx / Vue frontend]
    W -->|REST API /api| B[Spring Boot backend]
    B --> D[(MySQL database)]
    B --> M[SMTP email service]
    B --> F[Persistent file storage]
```

Vue provides the public portal and management interface. Spring Boot implements business logic, authentication and role-based access. MyBatis manages database queries and MySQL stores application records. Nginx serves the production frontend and routes API requests to the backend.

## Repository structure

```text
.
├── system/
│   ├── springboot/
│   │   ├── src/main/java/       # Controllers, services, mappers and security
│   │   ├── src/main/resources/  # Application configuration and mapper XML
│   │   ├── src/test/java/       # Backend tests
│   │   ├── database/            # SQL schema migration scripts
│   │   └── pom.xml
│   └── vue/
│       ├── src/                 # Pages, components, routing and localization
│       ├── public/              # Public static assets
│       ├── tests/               # Frontend tests
│       └── package.json
├── deploy/docker/               # Deployment scripts and container configuration
├── compose.yaml                 # Multi-container deployment
└── README.md
```

## Local development

### Prerequisites

- JDK 21 and Maven
- Node.js 22 LTS and npm
- MySQL

### 1. Clone the repository

```bash
git clone https://github.com/HRANJCE/CMT322-Penang-LRT-Community-Hub-Group-2.git
cd CMT322-Penang-LRT-Community-Hub-Group-2
```

### 2. Prepare the database

Create a local MySQL database named `project322`. Obtain an authorized, sanitized initial schema from the project team and apply the relevant migration scripts in [system/springboot/database](system/springboot/database).

A complete initial database dump and production credentials are not included in the current repository snapshot. Do not use historical account data as a development database.

Configure the backend using environment variables (`LRT_DB_USERNAME`, `LRT_DB_PASSWORD`, `LRT_DB_HOST`, `LRT_DB_PORT`, `LRT_DB_NAME`) or a private database configuration file as described in [application.yml](system/springboot/src/main/resources/application.yml).

### 3. Start the backend

```bash
cd system/springboot
mvn spring-boot:run
```

Default backend address: `http://localhost:9095`.

### 4. Start the frontend

Open a separate terminal from the repository root:

```bash
cd system/vue
npm ci
npm run dev
```

Default frontend address: `http://localhost:5173`.

Email verification requires a separately configured SMTP account. Camera-based QR scanning on mobile browsers generally requires a trusted HTTPS origin.

## Cloud deployment

Production deployment uses Docker Compose on Ubuntu with three isolated services:

- **web:** Nginx serving the frontend build and reverse-proxying requests to the backend.
- **backend:** Spring Boot executable JAR with externally supplied credentials.
- **db:** MySQL with persistent database storage.

Build artifacts are generated locally before upload to reduce cloud-server resource consumption. Deployment scripts support incremental releases, application health checks and an application rollback workflow. Database data and runtime files remain separate from application build artifacts.

Deployment resources:

- [Docker Compose configuration](compose.yaml)
- [Deployment scripts](deploy/docker)
- [Deployment notes (Chinese)](deploy/docker/README_Docker_CN.txt)

Initial deployment requires the authorized database schema, private runtime secrets and locally built artifacts. A valid HTTPS certificate and appropriate network configuration must be provided before public production use.

**Live demonstration:** Access details and authorized test accounts are provided separately by Group 2 for assessment.

## Security and privacy

- BCrypt password hashing and JWT authentication.
- Server-side session expiry, logout and role-based authorization.
- Login attempt limits and controlled password-reset verification.
- Restricted CORS origins and externalized database, mail and signing credentials.
- Privacy-aware handling of feedback translation and attachments.
- Persistent audit records for administrative activities.

Production credentials, private data, and active account access details must not be committed or shared publicly. Historical repository data should not be treated as sample fixtures.

## Testing

Backend tests cover community event registration, attendance, logistics, report export, translations, authentication and security-related behavior.

```bash
cd system/springboot
mvn test
```

Frontend tests cover selected upload and HTTP request behaviors. Build the production frontend with:

```bash
cd system/vue
npm ci
npm run build
```

## Academic information

- **Course:** CMT322 — Web Engineering & Technologies
- **Institution:** Universiti Sains Malaysia (USM)
- **Academic session:** 2026/2027, Semester 1
- **Project group:** Group 2
- **Project:** Penang LRT Community Hub

