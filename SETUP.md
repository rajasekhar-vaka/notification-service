# Local Development Setup Guide

## Quick Start

This guide helps you run the Notification Service locally.

## Prerequisites

- Java 17 or higher
- Maven 3.6+
- Docker and Docker Compose (for infrastructure)

## Setup Options

### Option 1: Full Stack with Docker (Recommended)

1. **Start Infrastructure Services**:
   ```bash
   docker-compose up -d postgres redis kafka zookeeper
   ```

2. **Build the Application**:
   ```bash
   mvn clean package -DskipTests
   ```

3. **Run the Application**:
   ```bash
   mvn spring-boot:run
   ```

4. **Access the Application**:
   - API: http://localhost:8080
   - Health Check: http://localhost:8080/actuator/health
   - Metrics: http://localhost:8080/actuator/metrics

### Option 2: Local Development (Without Infrastructure)

For quick testing without Docker:

1. **Use the local profile** (uses H2 in-memory database):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=local
   ```

2. **Access H2 Console**:
   - URL: http://localhost:8080/h2-console
   - JDBC URL: `jdbc:h2:mem:notifications`
   - Username: `sa`
   - Password: (leave empty)

Note: The local profile disables Kafka and Redis dependencies for easier testing.

## Testing the API

### Send a Notification

```bash
curl -X POST http://localhost:8080/api/v1/notifications \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "user123",
    "channel": "EMAIL",
    "templateId": "welcome_email",
    "priority": "HIGH",
    "data": {
      "userName": "John Doe",
      "email": "john@example.com"
    }
  }'
```

### Get Notification Status

```bash
curl http://localhost:8080/api/v1/notifications/{notificationId}
```

### Health Check

```bash
curl http://localhost:8080/actuator/health
```

## Troubleshooting

### Maven Build Issues

If you encounter network/DNS issues with Maven:

1. **Check Maven version**:
   ```bash
   mvn -version
   ```

2. **Clear Maven cache**:
   ```bash
   rm -rf ~/.m2/repository
   ```

3. **Use Maven offline mode** (after initial dependency download):
   ```bash
   mvn clean package -o
   ```

### Docker Issues

If Docker services fail to start:

1. **Check Docker status**:
   ```bash
   docker-compose ps
   ```

2. **View logs**:
   ```bash
   docker-compose logs -f kafka
   docker-compose logs -f postgres
   docker-compose logs -f redis
   ```

3. **Restart services**:
   ```bash
   docker-compose restart
   ```

## Development Profiles

- `default`: Uses PostgreSQL, Kafka, and Redis (requires Docker)
- `local`: Uses H2 database, disables Kafka and Redis
- `docker`: Configuration for running inside Docker container

## Next Steps

1. Review the API documentation in README.md
2. Check the project structure in `src/main/java`
3. Run tests with `mvn test`
4. Set up monitoring with Prometheus and Grafana (see docker-compose.yml)
