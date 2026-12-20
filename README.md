# EduIncluziv

Psychological and Educational Records Management Application for Schools.

## Project status

**Under development**

This repository contains the Java Spring Boot backend through Phase 11, including identity/security, registry and professional records, appointments/plans, private documents and dossiers, reports/PDF, institutional content, notifications/audit, role-specific dashboards, and the generated API handoff. The Phase A local baseline passed 171/171 backend tests, including 28 PostgreSQL/Testcontainers tests, and validated Flyway migrations V1–V12 with Docker available. Release acceptance remains partial: production dependency/security scanning, load measurements, and backup/restore operations remain unverified. See `docs/implementation-plan.md`, `docs/testing.md`, [`docs/openapi.json`](docs/openapi.json), and [`docs/frontend-integration.md`](docs/frontend-integration.md). Backend plan approval, file scanning/release, report policies, and operational requirements remain open. Frontend Phases 1–12 are implemented with documented limitations; Phase A local verification passed 193 Vitest tests and 12 mocked-API Playwright smoke tests. Educational-plan approval, document scanning/release, official/institutional reporting policy, and authenticated live workflow verification remain open. Phase 12 adds role-specific dashboards, supported account/MFA/session settings, and admin-only audit; live authenticated verification remains outstanding. Phase 11 adds role-visible blog, private regulations, and recipient notifications; regulation multipart documentation has a known OpenAPI omission. See [`docs/frontend/README.md`](docs/frontend/README.md) and [`docs/frontend/implementation-plan.md`](docs/frontend/implementation-plan.md).

The functionality and architecture described below represent the intended project scope. Implementation status will be updated as development progresses.

## 1. Overview

EduIncluziv is a web application designed to digitize and optimize psychological, psychopedagogical, and educational activities performed within a Resource Center for Inclusive Education (CREI — Centrul de Resurse pentru Educația Incluzivă).

The application provides a centralized platform for managing student beneficiaries, psychological and educational assessments, counseling sessions, educational interventions, individual educational plans, personal schedules, student dossiers, professional documents, and activity reports.

The original project was designed for the needs of the Resource Center for Inclusive Education within the Budești Theoretical High School in the Republic of Moldova.

The new implementation uses an independent Java Spring Boot backend with a modular monolith and a React frontend application. The frontend uses the documented REST contract and never accesses PostgreSQL directly. Current backend capabilities and acceptance limitations are tracked in `docs/implementation-plan.md`, `docs/testing.md`, and `docs/release-checklist.md`.

## 2. Problem statement

Educational specialists frequently manage psychological and educational information through paper-based records, spreadsheets, and separate electronic documents.

This approach introduces several problems:

- Fragmented student information.
- Difficult access to complete student histories.
- Duplicate records.
- Time-consuming report generation.
- Inefficient collaboration between specialists.
- Difficult monitoring of educational interventions.
- Limited control over access to confidential information.
- Increased risk of data loss and administrative errors.

EduIncluziv addresses these problems by providing a centralized, structured, and secure information management platform.

## 3. Project objectives

The main objectives are:

- Digitize psychological and educational records.
- Centralize student information.
- Improve collaboration between educational specialists.
- Facilitate student progress monitoring.
- Automate professional activity reporting.
- Simplify personal schedule management.
- Provide secure access to student dossiers.
- Reduce administrative workload.
- Protect sensitive personal information.
- Ensure maintainability and extensibility.

An additional academic objective is to demonstrate the practical application of 15 Gang of Four design patterns within a real-world software system.

## 4. User roles

| Role              | Description                                                                                                          |
| ----------------- | -------------------------------------------------------------------------------------------------------------------- |
| Administrator     | Manages users, roles, permissions, and administrative resources.                                                     |
| Psychologist      | Manages psychological assessments, counseling sessions, beneficiaries, and psychological reports.                    |
| Psychopedagogue   | Manages educational assessments, educational interventions, STAP records, and professional reports.                  |
| Support Teacher   | Manages assisted educational activities, students with special educational needs, sessions, and educational reports. |
| User without role | Can manage personal account settings but cannot access confidential educational records.                             |

Access to confidential records is determined by both professional roles and resource-specific authorization rules.

## 5. Student beneficiaries

The application supports three principal student statuses:

- `CES` — Students with special educational needs.
- `AT_RISK` — Students belonging to risk groups.
- `NORMAL` — Students without identified special educational needs or risk status.

Students may also participate in occasional psychological counseling and other educational support activities.

## 6. Planned functionality

### Authentication and authorization

- User registration.
- Email verification.
- Email and password authentication.
- Google OAuth authentication.
- Two-factor authentication.
- Recovery codes.
- Passkey authentication.
- Password recovery and modification.
- Session management.
- Role-based access control.
- Resource-level authorization.

### User management

- View registered users.
- Search and filter users.
- Assign and modify roles.
- Suspend and reactivate accounts.
- Manage profile information.
- Manage account security settings.

### Student management

- Create and update student records.
- View student profiles.
- Archive student records.
- Search and filter beneficiaries.
- Manage student categories.
- Assign specialists to students.
- View student history.

### Psychological and educational assessments

- Initial assessments.
- Psychological assessments.
- Psychopedagogical assessments.
- STAP assessments and reassessments.
- Assessment history.
- Professional observations.
- Recommendations.
- Associated documents.

### Counseling sessions and educational activities

- Individual sessions.
- Group sessions.
- Assisted educational activities.
- Assisted lessons.
- Participant management.
- Activity descriptions.
- Professional observations.
- Session statistics.

### Personal schedule

- Daily and weekly calendars.
- Appointment management.
- Recurring appointments.
- Personal activities.
- Student-related activities.
- Appointment conflict detection.

### Student dossiers

- Centralized student information.
- Assessment history.
- Counseling session history.
- Educational plans.
- Uploaded documents.
- Controlled document downloads.

### Educational plans and objectives

- Individual educational plans.
- Annual professional plans.
- Hierarchical objectives.
- Progress tracking.
- Plan lifecycle management.
- Controlled plan approval.

### Reports

- Psychological reports.
- Psychopedagogical reports.
- Support teacher reports.
- Institutional reports.
- Weekly reports.
- Monthly reports.
- Semester reports.
- Annual reports.
- Statistical summaries.
- PDF generation and export.

### Blog and events

- Institutional announcements.
- Educational events.
- Activity descriptions.
- Media attachments.
- Authorized content management.

### Normative documents

- Regulations.
- Job descriptions.
- Legislation.
- Methodologies.
- Professional guides.
- Role-specific document access.

### Dashboards and statistics

- Role-specific dashboards.
- Student statistics.
- Session statistics.
- Assessment statistics.
- Activity summaries.
- Upcoming appointments.

### Notifications and audit

- Account notifications.
- Role change notifications.
- Application events.
- Report notifications.
- Sensitive operation audit logs.
- Document access history.

## 7. System architecture

EduIncluziv follows a Client-Server architecture consisting of three main layers.

```mermaid
flowchart TD
    User[Educational Specialist]
    Frontend[React Frontend]
    Security[Spring Security]
    Controller[REST Controllers]
    Service[Business Services]
    Repository[JPA Repositories]
    Database[(PostgreSQL)]
    Storage[(Private File Storage)]
    Mail[Email Service]

    User --> Frontend
    Frontend -->|HTTPS / REST API| Security
    Security --> Controller
    Controller --> Service
    Service --> Repository
    Repository --> Database
    Service --> Storage
    Service --> Mail
```

The frontend is responsible for user interaction and presentation.

The backend handles:

- Authentication.
- Authorization.
- Business logic.
- Data validation.
- Persistence.
- Document management.
- Report generation.
- Application events.
- Audit logging.

The database provides centralized relational data storage.

Private file storage is used for uploaded documents and generated reports.

The backend is implemented as a Spring Boot modular monolith. Phases 1–10 include authentication, student registry, assessments, completed sessions, appointments, educational plans, private document/dossier support, reports, institutional content, notifications, audit, and dashboards. Phase 7 uploads remain quarantined until malware scanning and file policy are approved and integrated. PostgreSQL/Testcontainers verification requires a working Docker daemon.

## 8. Technology stack

### Backend

| Technology                    | Purpose                                    |
| ----------------------------- | ------------------------------------------ |
| Java 21                       | Main programming language                  |
| Spring Boot                   | Backend application framework              |
| Spring Web MVC                | REST API development                       |
| Spring Security               | Authentication and authorization           |
| Spring Data JPA               | Database access                            |
| Hibernate                     | Object-relational mapping                  |
| PostgreSQL                    | Relational database                        |
| Flyway                        | Database migrations                        |
| Lombok                        | Boilerplate reduction                      |
| MapStruct                     | Object mapping                             |
| Spring Mail                   | Email communication                        |
| Spring Actuator               | Health checks and monitoring               |
| Springdoc OpenAPI             | REST API documentation                     |
| Apache PDFBox / JasperReports | PDF report generation                      |
| Maven                         | Dependency management and build automation |
| JUnit 5                       | Automated testing                          |
| Mockito                       | Unit testing                               |
| Testcontainers                | Integration testing                        |

### Frontend

| Technology      | Purpose                       |
| --------------- | ----------------------------- |
| React           | User interface development    |
| TypeScript      | Static typing                 |
| Vite            | Build and development tooling |
| React Router    | Client-side routing           |
| TanStack Query  | Server state management       |
| Axios           | HTTP client                   |
| Shadcn UI       | Reusable UI components        |
| Tailwind CSS    | Responsive styling            |
| React Hook Form | Form management               |
| Zod             | Input validation              |
| React-i18next   | Internationalization          |
| Recharts        | Statistical visualization     |

### Infrastructure

- Docker.
- Docker Compose.
- PostgreSQL.
- Private file storage.
- Git.

Backend dependencies are pinned through the Maven project: Spring Boot 3.5.16, Java 21, Springdoc 2.10.1, and PDFBox 3.0.8. The repository has no backend Dockerfile; the React frontend is a static Vite application with a production Nginx container. The optional Compose frontend profile proxies same-origin API traffic to a Spring Boot host process; this does not constitute a complete production stack.

## 9. Repository structure

The current repository structure includes:

```text
EduIncluziv/
├── AGENTS.md
├── README.md
├── .gitignore
├── .env.example
├── docker-compose.yml
│
├── backend/
│   ├── pom.xml
│   ├── mvnw
│   ├── mvnw.cmd
│   └── src/
│       ├── main/
│       │   ├── java/
│       │   └── resources/
│       └── test/
│
└── docs/
    ├── TI-222_Josan_Mihai.docx
    ├── architecture.md
    ├── domain-model.md
    ├── database-design.md
    ├── api-reference.md
    ├── openapi.json
    ├── frontend-integration.md
    ├── release-checklist.md
    ├── security.md
    ├── functional-requirements.md
    ├── non-functional-requirements.md
    ├── design-patterns.md
    ├── implementation-plan.md
    ├── assumptions.md
    ├── testing.md
    └── backup-and-recovery.md
```

Files and directories will be created incrementally during development.

## 10. Backend modules

The backend uses package-by-feature organization.

```text
md.eduincluziv/
├── auth/
├── user/
├── student/
├── dossier/
├── assessment/
├── session/
├── appointment/
├── educationplan/
├── document/
├── report/
├── blog/
├── regulation/
├── dashboard/
├── notification/
├── audit/
├── security/
├── config/
└── common/
```

Each module is responsible for a specific business capability.

Layers such as controllers, services, repositories, DTOs, entities, validators, and infrastructure adapters are introduced according to the requirements of each module.

## 11. Design patterns

EduIncluziv is intended to demonstrate 15 GoF design patterns through real application behavior. The independent source audit currently classifies 13 as correct, one as Spring-framework-managed (Singleton), and one as partial (State, pending an approved plan-approver policy). See [the pattern audit](docs/design-pattern-audit.md) for implementation evidence and limitations.

### Creational patterns

| Pattern          | Intended application                              |
| ---------------- | ------------------------------------------------- |
| Singleton        | Shared infrastructure and Spring-managed services |
| Factory Method   | Report generator creation                         |
| Abstract Factory | Role-specific component families                  |
| Builder          | Complex reports, dossiers, and statistics objects |

### Structural patterns

| Pattern   | Intended application                             |
| --------- | ------------------------------------------------ |
| Adapter   | Integration of storage, email, and PDF libraries |
| Facade    | Aggregation of student dossier information       |
| Proxy     | Authorization of sensitive resource access       |
| Decorator | PDF report customization                         |
| Composite | Hierarchical educational objectives              |

### Behavioral patterns

| Pattern                 | Intended application                                |
| ----------------------- | --------------------------------------------------- |
| Strategy                | Interchangeable reporting and scheduling algorithms |
| Observer                | Application events and notifications                |
| Template Method         | Standardized report generation workflow             |
| Chain of Responsibility | Security and validation pipelines                   |
| State                   | Educational plan lifecycle                          |
| Command                 | Encapsulation of administrative operations          |

Additional enterprise patterns include:

- Repository.
- Dependency Injection.
- Data Transfer Object.
- Mapper.
- Specification.
- Service Layer.
- Unit of Work.

These patterns support the architecture but are not counted among the 15 mandatory GoF patterns.

Pattern implementations, UML diagrams, source references, and tests are documented in `docs/design-patterns.md` and `docs/design-pattern-audit.md`.

## 12. Main domain entities

The proposed domain model includes:

| Entity                      | Responsibility                               |
| --------------------------- | -------------------------------------------- |
| User                        | User account information                     |
| Role                        | Professional role                            |
| Permission                  | Authorization permission                     |
| AuthSession                 | Authentication session                       |
| Student                     | Student beneficiary                          |
| SchoolClass                 | School class                                 |
| StudentSpecialistAssignment | Association between students and specialists |
| Assessment                  | Psychological or educational assessment      |
| Session                     | Completed professional session               |
| SessionParticipant          | Association between sessions and students    |
| Appointment                 | Scheduled professional activity              |
| RecurrenceRule              | Recurring appointment configuration          |
| EducationPlan               | Individual educational plan                  |
| AnnualPlan                  | Professional annual plan                     |
| Objective                   | Educational objective                        |
| ProgressEntry               | Recorded objective progress                  |
| Document                    | Uploaded document metadata                   |
| Report                      | Generated activity report                    |
| BlogPost                    | Institutional announcement or event          |
| Regulation                  | Normative document                           |
| Notification                | User notification                            |
| AuditLog                    | Security and activity audit information      |

The final database schema and entity relationships will be documented during implementation.

## 13. REST API

All REST API endpoints use the following base path:

`/api/v1`

The implemented controller routes are listed in [`docs/api-reference.md`](docs/api-reference.md); the machine-readable schemas and security declarations are in [`docs/openapi.json`](docs/openapi.json). Primary resource groups include:

| Resource          | Base endpoint             |
| ----------------- | ------------------------- |
| Authentication    | `/api/v1/auth`            |
| Users             | `/api/v1/users`           |
| Students          | `/api/v1/students`        |
| Assessments       | `/api/v1/assessments`     |
| Sessions          | `/api/v1/sessions`        |
| Appointments      | `/api/v1/appointments`    |
| Documents         | `/api/v1/documents`       |
| Educational plans | `/api/v1/education-plans` |
| Reports           | `/api/v1/reports`         |
| Blog posts        | `/api/v1/blog-posts`      |
| Regulations       | `/api/v1/regulations`     |
| Dashboard         | `/api/v1/dashboard`       |
| Notifications     | `/api/v1/notifications`   |

OpenAPI and Swagger UI are available in the development profile and disabled in production by default. The checked-in OpenAPI snapshot is generated from runtime controllers and currently describes the full backend route set.

Expected development documentation endpoints:

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI specification: `http://localhost:8080/v3/api-docs`

The development profile exposes these endpoints. Production disables OpenAPI and Swagger UI by default.

## 14. Functional requirements

The system must:

- Authenticate and authorize users.
- Support professional role management.
- Manage student beneficiaries.
- Manage psychological and educational assessments.
- Manage individual and group sessions.
- Manage specialist schedules.
- Manage digital student dossiers.
- Manage educational plans and objectives.
- Generate professional reports.
- Export reports as PDF.
- Provide professional document access.
- Publish institutional events.
- Display role-specific statistics.
- Protect confidential educational records.
- Maintain relevant audit information.

Detailed requirements will be maintained in `docs/functional-requirements.md`.

## 15. Non-functional requirements

### Performance

The application targets:

- Response times of no more than two seconds for ordinary operations under the defined workload.
- Support for at least 10 concurrent users.
- Efficient management of hundreds of student dossiers and related records.

Performance targets must be verified through testing.

### Security

The application must provide:

- Secure authentication.
- Password hashing.
- Role-based access control.
- Resource-specific authorization.
- Two-factor authentication.
- Secure session management.
- Secure file storage.
- Audit logging.

### Maintainability

The application must follow SOLID principles and modular architecture.

### Scalability

The architecture must support increasing numbers of students, users, documents, and reports.

### Compatibility

The frontend must support modern browsers and common desktop and mobile devices.

### Reliability

The application must support transaction management, consistent error handling, health checks, and documented backup and recovery procedures.

### Localization

Romanian is the primary user interface language.

The architecture should allow additional languages, including English and Russian.

### Data protection

The application must apply least-privilege access, data minimization, confidentiality, controlled retention, and secure storage.

Detailed requirements will be maintained in `docs/non-functional-requirements.md`.

## 16. Getting started

### Prerequisites

The following tools are expected to be required:

- Java 21.
- The checked-in Maven Wrapper (`backend/mvnw`); a separate Maven installation is not required.
- Node.js 22.13.0 or later in the Node.js 22 line.
- npm with the checked-in `frontend/package-lock.json`.
- A running Docker daemon for PostgreSQL/Testcontainers backend tests and Chromium installation. Docker Compose is also used for optional local PostgreSQL and frontend services.
- Git.

### Clone the repository

```bash
git clone <repository-url>
cd EduIncluziv
```

### Environment configuration

Copy the committed placeholder configuration and replace the local-only database password:

```bash
cp .env.example .env
```

Configure the required environment variables.

Expected variables include:

```dotenv
POSTGRES_DB=eduincluziv
POSTGRES_USER=eduincluziv_dev
POSTGRES_PASSWORD=replace-with-a-local-only-password
DATABASE_USERNAME=eduincluziv_dev
DATABASE_PASSWORD=replace-with-a-local-only-password
APPLICATION_TIME_ZONE=Europe/Chisinau
```

Never commit production credentials.

The root and frontend `.env.example` files list the supported settings using safe placeholders or public browser configuration. Keep local SMTP and MFA values in the ignored `.env` file; CI does not use provider or production credentials.

### Start infrastructure

Start PostgreSQL:

```bash
docker compose up -d
```

The backend uses the SMTP provider configured in `.env`. Gmail delivery uses `smtp.gmail.com:587`, SMTP authentication, STARTTLS, and a Google App Password. Mailpit is opt-in for local inbox testing only: start it with `docker compose --profile mailpit up -d mailpit`; view captured messages at `http://localhost:8025`. The optional frontend service is excluded unless its `frontend` profile is enabled.

### Start the backend

Start the backend from its directory. It imports the root `.env` file when present; environment variables can also be provided by the deployment environment:

```bash
cd backend
./mvnw spring-boot:run
```

Expected backend address:

`http://localhost:8080`

### Start the frontend in development

```bash
cd frontend
npm ci
npm run dev
```

Expected frontend address:

`http://localhost:5173`

The backend currently includes account registration, verification and recovery, session authentication, TOTP MFA, user administration, audit records, student/class management, assessments, completed professional sessions, appointments, educational plans, private document metadata/storage, a bounded student dossier API, report/PDF, blog, regulation, notification, and dashboard endpoints. Individual reports are assignment-scoped activity summaries with aggregate totals and no clinical narrative; institutional report generation remains disabled until disclosure policy is approved. Academic-year boundaries and official report templates remain unapproved; generated PDFs omit confidentiality/draft/non-official markings by explicit user request and are not thereby approved official forms. Uploaded documents remain quarantined because malware scanning policy and integration are not configured. Mail delivery requires SMTP configuration. MFA enrollment requires encryption secret and salt configuration. Frontend Phases 1–13 are implemented with limitations; Phase 13 is PARTIAL pending authenticated live workflows and manual accessibility checks. Phase 14 adds a non-root frontend container and optional local Compose profile, but the backend is not containerized in this repository and no integrated or HTTPS production deployment was verified. Regulation multipart OpenAPI documentation, blog content confidentiality, and email action handoff limitations remain recorded in the frontend plan. The Phase A PostgreSQL/Testcontainers and Flyway baseline passed locally; remote CI execution, production security scanning, performance, and backup/restore remain unverified. See `docs/release-checklist.md`, `docs/deployment.md`, and `docs/frontend/implementation-plan.md`.

## 17. Testing

### Backend tests

From the backend directory:

```bash
./mvnw -B clean verify
```

This Maven verification lifecycle compiles the backend, runs unit and PostgreSQL-backed Testcontainers tests, and validates Flyway migrations. A working Docker daemon is required; PostgreSQL integration tests are mandatory and must not be skipped when Docker is unavailable. Each Testcontainers suite starts an isolated PostgreSQL container with fictional test data.

Other useful backend commands are:

```bash
./mvnw -B test
./mvnw verify
```

Create a production build:

```bash
./mvnw clean package
```

### Frontend verification

From the frontend directory, install exactly from the npm lockfile and run the combined quality gate plus checked-in OpenAPI drift check:

```bash
npm ci
npm run test:verify
npm run api:types:check
```

`test:verify` runs TypeScript, ESLint, Prettier, Vitest, and the production build. ESLint currently reports one documented TanStack Table/React Compiler warning and no errors.

### Playwright browser smoke tests

Install Chromium and its operating-system dependencies, then run the browser smoke suite:

```bash
./node_modules/.bin/playwright install --with-deps chromium
npm run test:e2e -- --workers=2
```

The Playwright suite starts a local production preview and uses fictional mocked API responses. It verifies UI behavior and does not validate live Spring Boot API behavior or backend authorization.

### Continuous integration

GitHub Actions runs these jobs for pull requests to `main`, pushes to `main`, and manual dispatch:

- **Backend verify** — Java 21, Maven Wrapper, Docker/Testcontainers, Flyway, and mandatory integration-report checks.
- **Frontend verify** — Node.js 22, `npm ci`, `test:verify`, and API type drift verification.
- **Mocked API UI Smoke Tests** — Chromium Playwright tests against the local production preview and mocked API responses.
- **Secret Scan** — Gitleaks scans reachable Git history and checked-out files with findings redacted from command output.

The workflow uses no production credentials, does not deploy, and does not publish container images. ArchUnit 1.5.1 tests run in the normal Maven test lifecycle, so `./mvnw -B clean verify` executes the production module-boundary scan and its rule-effectiveness fixtures. The mandatory Surefire report guard also requires both architecture suites to execute without skips. Existing architecture violations are tracked as exact temporary baseline entries; a passing ratchet prevents new violations but does not mean the application is already fully compliant with the target module boundaries.

Workflow configuration and local results are documented in the Phase B implementation record under `docs/ass/implementation/phase-b/`. A local pass or valid workflow file is not evidence of a remote GitHub Actions run. Remote execution requires a push, and required branch-protection checks must be configured separately by a repository administrator. These checks do not establish production readiness or live API authorization coverage.

The API drift command reads `docs/openapi.json`; that specification must be included in any clean checkout that runs the frontend verification job.

### Testing strategy

The project will include:

- Unit tests.
- Integration tests.
- Repository tests.
- REST API tests.
- Authentication tests.
- Authorization tests.
- Design pattern tests.
- Report generation tests.
- File handling tests.
- Performance tests.

Test data must be entirely fictional.

Automated tests must verify actual business behavior and security constraints.

## 18. Development roadmap

| Phase | Description                                       | Status                                                                                                           |
| ----- | ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------- |
| 1     | Project foundation and infrastructure             | Implemented; PostgreSQL migrations verified with Testcontainers                                                  |
| 2     | Authentication and user management                | Implemented; migrations verified with Testcontainers                                                             |
| 3     | Student management                                | Implemented; resource access and PostgreSQL queries verified                                                     |
| 4     | Assessments and sessions                          | Implemented; PostgreSQL/Testcontainers baseline passed locally; remote CI pending                                 |
| 5     | Appointments and scheduling                       | Implemented; PostgreSQL/Testcontainers baseline passed locally; remote CI pending                                 |
| 6     | Educational plans and objectives                  | Implemented; PostgreSQL/Testcontainers baseline passed locally; approval policy unresolved                        |
| 7     | Documents and student dossiers                    | Implemented with quarantine/download blocker; PostgreSQL/Testcontainers baseline passed locally                   |
| 8     | Reports and PDF generation                        | Implemented with academic-calendar/template and institutional-disclosure blockers; baseline passed locally        |
| 9     | Blog, regulations, notifications, commands, audit | Implemented; verification varies                                                                                 |
| 10    | Dashboards and operational hardening              | Partial; performance/recovery evidence pending                                                                   |
| 11    | Release contract and frontend handoff             | Implemented; overall readiness partial                                                                           |
| 12    | React frontend feature implementation             | Implemented with backend and policy limitations                                                                  |
| 13    | Frontend integration and hardening                | Implemented with limitations; current backend integration and manual AT checks outstanding                       |
| 14    | Frontend deployment and final acceptance          | Container/configuration added; image build, integrated stack, HTTPS and production acceptance remain unverified  |

The detailed implementation roadmap will be maintained in `docs/implementation-plan.md`.

Frontend deployment instructions, the release checklist, and current verification evidence are maintained in [`docs/frontend/deployment.md`](docs/frontend/deployment.md), [`docs/frontend/release-checklist.md`](docs/frontend/release-checklist.md), and [`docs/frontend/implementation-plan.md`](docs/frontend/implementation-plan.md). The full-system deployment boundary and unsupported production topology are documented in [`docs/deployment.md`](docs/deployment.md).

## 19. Security considerations

EduIncluziv processes sensitive psychological and educational information about minors.

The application must apply strict confidentiality and least-privilege principles.

Production deployment requires appropriate security configuration, access policies, secure storage, backup infrastructure, and verification of applicable data protection obligations.

Implementation of technical security controls alone does not establish legal compliance.

Never use real student information in development environments or automated tests.

## 20. Documentation

The project documentation is maintained in the `docs/` directory.

The original thesis document describes the previous Next.js full-stack implementation and provides the initial business requirements.

The new implementation preserves the educational purpose of the application while adopting a separate Java Spring Boot backend and React frontend.

Additional architectural decisions and proposed functionality must be documented separately from the original requirements.

## 21. Academic context

EduIncluziv originates from an academic software engineering project titled:

**Aplicație pentru evidența psihologică și educațională în școală**

**Psychological and Educational Records Management Application for School**

The new implementation extends the project through object-oriented software architecture and the practical application of GoF design patterns.

Institution:

Technical University of Moldova.

## 22. License

A software license has not yet been selected.

The project's licensing terms must be established before public distribution.
