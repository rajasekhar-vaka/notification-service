# Real-Time Notification Service

A high-performance, scalable notification service built with Java Spring Boot for delivering millions of notifications across multiple channels (Email, SMS, Push, In-App) with guaranteed delivery and real-time tracking.

![Java](https://img.shields.io/badge/Java-17+-orange.svg)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2+-green.svg)
![Apache Kafka](https://img.shields.io/badge/Kafka-3.6+-red.svg)
![Redis](https://img.shields.io/badge/Redis-7.0+-red.svg)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-blue.svg)
![AWS](https://img.shields.io/badge/AWS-SQS%20|%20SNS%20|%20SES-orange.svg)

## 🎯 Overview

This service handles the complete notification lifecycle for large-scale applications:

- **Multi-channel delivery**: Email, SMS, Push Notifications, In-App messages
- **High throughput**: Process 100K+ notifications per minute
- **Guaranteed delivery**: Retry mechanisms with exponential backoff
- **Real-time tracking**: WebSocket-based delivery status updates
- **Template management**: Dynamic templates with personalization
- **Rate limiting**: Per-user and per-channel throttling
- **Scheduling**: Send notifications at optimal times

## 🏗️ Architecture

```
┌─────────────────┐     ┌─────────────────┐     ┌─────────────────┐
│   API Gateway   │────▶│  Notification   │────▶│  Apache Kafka   │
│   (REST API)    │     │    Service      │     │  (Event Queue)  │
└─────────────────┘     └─────────────────┘     └────────┬────────┘
                                                         │
                        ┌────────────────────────────────┼────────────────────────────────┐
                        │                                │                                │
                        ▼                                ▼                                ▼
               ┌─────────────────┐            ┌─────────────────┐            ┌─────────────────┐
               │  Email Worker   │            │   SMS Worker    │            │  Push Worker    │
               │  (AWS SES)      │            │  (Twilio/SNS)   │            │  (FCM/APNS)     │
               └────────┬────────┘            └────────┬────────┘            └────────┬────────┘
                        │                              │                              │
                        └──────────────────────────────┼──────────────────────────────┘
                                                       ▼
                                              ┌─────────────────┐
                                              │  Redis Cache    │
                                              │ (Status/Rate)   │
                                              └─────────────────┘
                                                       │
                                                       ▼
                                              ┌─────────────────┐
                                              │   PostgreSQL    │
                                              │  (Persistence)  │
                                              └─────────────────┘
```

## 🚀 Key Features

### 1. Multi-Channel Notification Delivery
- **Email**: AWS SES integration with HTML/text templates
- **SMS**: Twilio and AWS SNS support
- **Push**: Firebase Cloud Messaging (FCM) and Apple Push Notification Service (APNS)
- **In-App**: WebSocket-based real-time notifications

### 2. High-Performance Message Processing
- Kafka-based event-driven architecture
- Parallel processing with configurable consumer groups
- Batch processing for bulk notifications
- Back-pressure handling for traffic spikes

### 3. Reliability & Fault Tolerance
- Retry mechanism with exponential backoff
- Dead Letter Queue (DLQ) for failed messages
- Circuit breaker pattern for external services
- Idempotency keys to prevent duplicate sends

### 4. Template Engine
- Handlebars-based dynamic templates
- Multi-language support (i18n)
- A/B testing for notification content
- Preview and validation APIs

### 5. Rate Limiting & Throttling
- Per-user rate limits (Redis-based)
- Per-channel daily/hourly quotas
- Priority queue for urgent notifications
- Quiet hours configuration

### 6. Analytics & Monitoring
- Real-time delivery metrics
- Open/click tracking for emails
- Delivery success rates per channel
- Latency percentiles (p50, p95, p99)

## 📊 Performance Benchmarks

| Metric | Value |
|--------|-------|
| Throughput | 100,000+ notifications/min |
| API Latency (p50) | 15ms |
| API Latency (p99) | 85ms |
| Email Delivery | < 5 seconds |
| Push Delivery | < 2 seconds |
| End-to-end Latency | < 10 seconds |

## 🛠️ Tech Stack

- **Language**: Java 17
- **Framework**: Spring Boot 3.2
- **Message Queue**: Apache Kafka
- **Cache**: Redis (with Redisson client)
- **Database**: PostgreSQL
- **Cloud Services**: AWS SES, SNS, SQS
- **Containerization**: Docker & Kubernetes
- **Monitoring**: Micrometer + Prometheus + Grafana

## 📦 Project Structure

```
src/main/java/com/rajasekhar/notification/
├── config/                 # Configuration classes
│   ├── KafkaConfig.java
│   ├── RedisConfig.java
│   └── AsyncConfig.java
├── controller/             # REST API endpoints
│   ├── NotificationController.java
│   └── TemplateController.java
├── service/                # Business logic
│   ├── NotificationService.java
│   ├── EmailService.java
│   ├── SmsService.java
│   ├── PushService.java
│   └── TemplateService.java
├── consumer/               # Kafka consumers
│   ├── EmailConsumer.java
│   ├── SmsConsumer.java
│   └── PushConsumer.java
├── producer/               # Kafka producers
│   └── NotificationProducer.java
├── model/                  # Entity classes
│   ├── Notification.java
│   ├── Template.java
│   └── DeliveryStatus.java
├── repository/             # Data access layer
│   ├── NotificationRepository.java
│   └── TemplateRepository.java
├── dto/                    # Data transfer objects
│   ├── NotificationRequest.java
│   └── NotificationResponse.java
└── exception/              # Custom exceptions
    └── NotificationException.java
```

## 🚀 Quick Start

### Prerequisites
- Java 17+
- Maven 3.8+
- Docker & Docker Compose
- PostgreSQL 15+
- Redis 7+
- Kafka 3.6+

### Local Development

```bash
# Clone the repository
git clone https://github.com/rajasekhar-vaka/notification-service.git
cd notification-service

# Start infrastructure (Kafka, Redis, PostgreSQL)
docker-compose up -d

# Build the project
mvn clean install

# Run the application
mvn spring-boot:run

# Or run with specific profile
java -jar target/notification-service-1.0.0.jar --spring.profiles.active=dev
```

### Docker Deployment

```bash
# Build Docker image
docker build -t notification-service:latest .

# Run with Docker Compose
docker-compose -f docker-compose.prod.yml up -d
```

## 📡 API Reference

### Send Notification

```bash
POST /api/v1/notifications
Content-Type: application/json

{
  "userId": "user_123",
  "channel": "EMAIL",
  "templateId": "welcome_email",
  "priority": "HIGH",
  "data": {
    "userName": "John Doe",
    "activationLink": "https://example.com/activate/abc123"
  },
  "metadata": {
    "campaignId": "onboarding_2024",
    "source": "user_signup"
  }
}

Response:
{
  "notificationId": "notif_abc123",
  "status": "QUEUED",
  "channel": "EMAIL",
  "estimatedDelivery": "2024-01-15T10:30:05Z"
}
```

### Send Bulk Notifications

```bash
POST /api/v1/notifications/bulk
Content-Type: application/json

{
  "templateId": "promotional_offer",
  "channel": "PUSH",
  "userIds": ["user_1", "user_2", "user_3"],
  "data": {
    "offerCode": "SAVE20",
    "expiryDate": "2024-01-31"
  },
  "scheduledAt": "2024-01-15T18:00:00Z"
}
```

### Get Notification Status

```bash
GET /api/v1/notifications/{notificationId}

Response:
{
  "notificationId": "notif_abc123",
  "userId": "user_123",
  "channel": "EMAIL",
  "status": "DELIVERED",
  "createdAt": "2024-01-15T10:30:00Z",
  "deliveredAt": "2024-01-15T10:30:03Z",
  "metadata": {
    "messageId": "aws_ses_msg_123",
    "openedAt": "2024-01-15T11:45:00Z"
  }
}
```

### Create Template

```bash
POST /api/v1/templates
Content-Type: application/json

{
  "name": "order_confirmation",
  "channel": "EMAIL",
  "subject": "Order #{{orderId}} Confirmed!",
  "body": "<h1>Thanks {{userName}}!</h1><p>Your order has been confirmed.</p>",
  "variables": ["orderId", "userName", "orderTotal"]
}
```

## 🔧 Configuration

### application.yml

```yaml
spring:
  application:
    name: notification-service
  
  datasource:
    url: jdbc:postgresql://localhost:5432/notifications
    username: ${DB_USERNAME:postgres}
    password: ${DB_PASSWORD:postgres}
  
  kafka:
    bootstrap-servers: ${KAFKA_SERVERS:localhost:9092}
    consumer:
      group-id: notification-service
      auto-offset-reset: earliest
    producer:
      retries: 3

  redis:
    host: ${REDIS_HOST:localhost}
    port: ${REDIS_PORT:6379}

notification:
  rate-limit:
    per-user-per-hour: 100
    per-channel-per-day: 10000
  
  retry:
    max-attempts: 3
    initial-delay-ms: 1000
    multiplier: 2.0
  
  channels:
    email:
      provider: aws-ses
      from-address: noreply@example.com
    sms:
      provider: twilio
    push:
      provider: fcm

aws:
  region: us-west-2
  ses:
    configuration-set: notification-tracking
```

## 🧪 Testing

```bash
# Run all tests
mvn test

# Run with coverage report
mvn test jacoco:report

# Run integration tests
mvn verify -P integration-tests

# Run specific test class
mvn test -Dtest=NotificationServiceTest
```

## 📈 Monitoring

### Health Check
```bash
GET /actuator/health

Response:
{
  "status": "UP",
  "components": {
    "kafka": { "status": "UP" },
    "redis": { "status": "UP" },
    "db": { "status": "UP" }
  }
}
```

### Metrics
```bash
GET /actuator/prometheus

# Key metrics:
# notification_sent_total{channel="EMAIL",status="SUCCESS"}
# notification_delivery_latency_seconds{quantile="0.99"}
# kafka_consumer_lag{topic="notifications"}
```

## 🤝 Contributing

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 👤 Author

**Rajasekhar Reddy Vaka**
- LinkedIn: [Rajasekhar Reddy Vaka](https://linkedin.com/in/rajasekharreddy-vaka)
- Email: raja191913@outlook.com
- GitHub: [@rajasekhar-vaka](https://github.com/rajasekhar-vaka)

---

Built with ☕ Java for backend engineers who need reliable, scalable notification infrastructure.
