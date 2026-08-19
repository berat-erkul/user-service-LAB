<img src="https://capsule-render.vercel.app/api?type=waving&color=0:0F2027,50:203A43,100:2C5364&height=180&section=header&text=User%20Service&fontSize=40&fontColor=ffffff&animation=fadeIn&fontAlignY=36&desc=User%20Management%20%C2%B7%20Keycloak%20Sync&descAlignY=54&descAlign=50" width="100%"/>

<div align="center">
  <a href="https://github.com/berat-erkul/TicketinApp"><img src="https://img.shields.io/badge/System_Overview-TicketinApp-2C5364?style=for-the-badge" /></a>
</div>

<div align="center">

![Java](https://img.shields.io/badge/Java-11-orange?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.3.4-brightgreen?style=for-the-badge&logo=springboot&logoColor=white)
![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-Hoxton.SR8-6DB33F?style=for-the-badge&logo=spring&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Database-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Keycloak](https://img.shields.io/badge/Keycloak-Identity%20Provider-red?style=for-the-badge&logo=keycloak&logoColor=white)
![OpenFeign](https://img.shields.io/badge/OpenFeign-Inter--Service-orange?style=for-the-badge)
![Eureka](https://img.shields.io/badge/Eureka-Service%20Discovery-blue?style=for-the-badge)
![Resilience4j](https://img.shields.io/badge/Resilience4j-Circuit%20Breaker-purple?style=for-the-badge)

</div>

User management microservice for the TicketinApp system. It owns the `User` and `Role` domain data, exposes CRUD endpoints secured with role-based access control, and keeps its user records in sync with Keycloak so authentication stays consistent across the platform.

## 🧭 System context

This service is one of several microservices that make up **TicketinApp**, a Spring Boot / Spring Cloud based ticketing platform (API Gateway, service discovery, config server, and dedicated services for users, projects and tasks). See the main repository: [TicketinApp](https://github.com/berat-erkul/TicketinApp).

## 🛠️ Tech stack

- Java 11
- Spring Boot 2.3.4.RELEASE / Spring Cloud Hoxton.SR8
- Spring Web, Spring Data JPA, Spring Validation, Spring Security
- Spring Cloud Config Client (+ Vault config support), Spring Cloud Netflix Eureka Client
- Spring Cloud OpenFeign + Spring Cloud LoadBalancer (inter-service calls to Project and Task services)
- Resilience4j (circuit breaker / bulkhead) via Spring Cloud CircuitBreaker
- Keycloak Spring Boot Adapter + Keycloak Admin Client 18.0.0
- PostgreSQL, Hibernate
- Spring Boot Actuator, Micrometer + Prometheus registry
- Spring Cloud Sleuth + Zipkin (distributed tracing)
- springdoc-openapi (Swagger UI), Log4j2, Lombok, ModelMapper

## ✨ Key features

- **User CRUD**: create, read (single/all), update and delete users, backed by a `User` JPA entity with soft-delete and audit fields (`BaseEntity`).
- **Role-based access control**: endpoints are protected with `@RolesAllowed` (`Admin`, `Manager`), enforced through Spring Security and JWT tokens issued by Keycloak.
- **Keycloak synchronization**: `KeycloakServiceImpl` creates/updates/deletes the corresponding Keycloak user and role mapping whenever a user is created, updated or deleted, so the identity provider and the local database never drift apart.
- **Keycloak bootstrap**: `KeycloakUserInitializer` provisions baseline data in Keycloak on startup.
- **Employee/manager helper endpoints**: dedicated endpoints to list active employees (for task assignment) and to check whether a username exists / belongs to an employee, used by other services.
- **Inter-service communication**: Feign clients (`ProjectClient`, `TaskClient`) with a `FeignClientInterceptor` that propagates the caller's JWT, used to block user deletion when the user still has active projects or tasks.
- **Service discovery & config**: registers with Eureka and pulls its configuration from a central Spring Cloud Config Server (via `bootstrap.yml`), with optional Vault-backed secrets.
- **Consistent API responses**: all endpoints return a `ResponseWrapper`/`ExceptionWrapper` envelope, with a `GlobalExceptionHandler` for validation and domain errors.
- **Observability**: Actuator health/info endpoints, Prometheus metrics, and Sleuth/Zipkin tracing.
- **API documentation**: interactive Swagger UI via springdoc-openapi.

### 📍 Endpoints (`/api/v1/user`)

| Method | Path | Description | Roles |
|---|---|---|---|
| `POST` | `/create` | Create a new user | Admin |
| `GET` | `/read/all` | List all users | Admin |
| `GET` | `/read/employees` | List active users with the Employee role | Admin, Manager |
| `GET` | `/read/{userName}` | Get a user by username | Admin |
| `GET` | `/check/{username}` | Check whether a username exists | Admin, Manager |
| `GET` | `/check/employee/{username}` | Check whether a username exists and has the Employee role | Admin, Manager |
| `PUT` | `/update/{username}` | Update a user | Admin |
| `DELETE` | `/delete/{userName}` | Delete a user (blocked if active projects/tasks exist) | Admin |

## 🚀 Running the service

The service reads its full configuration (port, database URL fallback aside, JPA settings, Keycloak realm/client, Eureka URL, etc.) from the central config server, so a **config-service** and **discovery-service** instance should be running first for the service to start normally.

### With Maven

```bash
mvn clean install
mvn spring-boot:run
```

### With Docker

```bash
docker build -t user-service .
docker run --env-file .env -p 8081:8081 user-service
```

> The Dockerfile builds the jar with Maven and runs it on a JRE 11 base image.

## ⚙️ Configuration

Configuration values are resolved by Spring Cloud Config at startup (`bootstrap.yml`), with the following externally supplied values:

| Variable | Purpose |
|---|---|
| `CENTRAL_CONFIG_SERVER_URI` | URL of the Spring Cloud Config Server |
| `USER_DB_URL` | JDBC URL of the PostgreSQL database |
| `USER_DB_USERNAME` | Database username |
| `USER_DB_PASSWORD` | Database password |
| `USER_KEYCLOAK_CREDENTIALS` | Keycloak client secret used by this service |
| `USER_KEYCLOAK_MASTER_USERNAME` | Keycloak admin username (for the admin client) |
| `USER_KEYCLOAK_MASTER_PASSWORD` | Keycloak admin password |
| `USER_KEYCLOAK_MASTER_REALM` | Keycloak master realm name |
| `USER_KEYCLOAK_MASTER_CLIENT` | Keycloak admin CLI client id |
| `VAULT_ROLE_ID` / `VAULT_SECRET_ID` | Vault AppRole credentials, if Vault-based config is enabled |

No secret values are stored in this repository — all of the above are injected at runtime via environment variables or the config server.

## 🔗 Related services

Part of the TicketinApp ecosystem:

| Service | Description |
|---|---|
| [TicketinApp](https://github.com/berat-erkul/TicketinApp) | Main repository / system overview |
| [config-service-LAB](https://github.com/berat-erkul/config-service-LAB) | Centralized configuration server |
| [discovery-service-LAB](https://github.com/berat-erkul/discovery-service-LAB) | Eureka service discovery |
| [gateway-service-LAB](https://github.com/berat-erkul/gateway-service-LAB) | API gateway |
| [user-service-LAB](https://github.com/berat-erkul/user-service-LAB) | **This service** — user & role management |
| [task-service-LAB](https://github.com/berat-erkul/task-service-LAB) | Task management |
| [project-service-LAB](https://github.com/berat-erkul/project-service-LAB) | Project management |
| [web-ui-service-LAB](https://github.com/berat-erkul/web-ui-service-LAB) | Web frontend |
| [mobile-ticketing-app-LAB](https://github.com/berat-erkul/mobile-ticketing-app-LAB) | Mobile client |

<div align="center">

<a href="https://github.com/berat-erkul/TicketinApp"><img src="https://img.shields.io/badge/%E2%86%90_Back_to-TicketinApp-2C5364?style=for-the-badge" /></a>

</div>
