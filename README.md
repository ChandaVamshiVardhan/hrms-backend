# HRMS Backend - Worker Attendance & Overtime Settlement System

## Overview

A Spring Boot 3.2+ backend system built for construction industry HR management. Tracks daily worker attendance, automatically calculates overtime, and provides monthly settlement reports with Redis caching for real-time active worker tracking.

**Tech Stack:**
- Java 17+
- Spring Boot 3.2.0
- PostgreSQL (via Supabase)
- Redis for caching
- Hibernate/JPA
- Maven

---

## Setup Instructions

### Prerequisites

- Java 17+
- Maven 3.6+
- PostgreSQL 12+ (or Supabase account)
- Redis 6.0+ (or local Redis instance)

### 1. Clone and Setup

```bash
git clone <your-repo-url> hrms-backend
cd hrms-backend
mvn clean install
```

### 2. Database Setup (Supabase PostgreSQL)

1. Create a free account at https://supabase.com
2. Create a new project
3. Note your connection string: `postgresql://[user]:[password]@[host]:[port]/[database]`
4. Create database schema:

```sql
-- Tables will be auto-created by Hibernate on first run (ddl-auto: create-drop in dev)
-- For production, use: ddl-auto: validate
```

### 3. Environment Configuration

#### Local Development (application-dev.yml already configured)

```bash
# Ensure PostgreSQL is running locally
# Default dev settings:
# - DB URL: jdbc:postgresql://localhost:5432/hrms_dev
# - Username: postgres
# - Password: postgres
# - Redis: localhost:6379

# Run the app
mvn spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=dev"
```

#### Staging (Supabase)

Create `.env` file:
```
DATABASE_URL=postgresql://[user]:[password]@[host]:[port]/[database]
REDIS_HOST=your-redis-host
REDIS_PORT=6379
```

Run with staging profile:
```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=staging"
```

#### Production

Set environment variables and run:
```bash
export DATABASE_URL=postgresql://...
export DATABASE_USERNAME=...
export DATABASE_PASSWORD=...
export REDIS_HOST=...
export REDIS_PORT=6379
mvn spring-boot:run -Dspring-boot.run.arguments="--spring.profiles.active=prod"
```

### 4. Redis Setup

**Local Redis:**
```bash
# Mac
brew install redis
brew services start redis

# Linux
sudo apt-get install redis-server
sudo systemctl start redis-server

# Windows (using WSL or Docker)
docker run -d -p 6379:6379 redis:latest
```

**Cloud Redis:**
- Supabase Redis: Use `redis://[endpoint]:[port]`
- AWS ElastiCache, Azure Cache, or other managed services

### 5. Verify Setup

```bash
# API Health Check
curl http://localhost:8080/api/attendance/active

# Should return: []
```

---

## API Documentation

### Base URL
```
http://localhost:8080/api
```

### Attendance Endpoints

#### 1. Clock In
```http
POST /attendance/clock-in
Content-Type: application/json

{
  "workerId": 1,
  "siteId": 1
}

Response (201 Created):
{
  "id": 1,
  "workerId": 1,
  "workerName": "Rajesh Kumar",
  "siteId": 1,
  "siteName": "Greenfield Phase 2",
  "clockInTime": "2026-05-25T08:00:00",
  "clockOutTime": null,
  "totalHoursWorked": null,
  "overtimeHours": null,
  "flagged": false
}
```

#### 2. Clock Out
```http
POST /attendance/clock-out
Content-Type: application/json

{
  "workerId": 1
}

Response (200 OK):
{
  "id": 1,
  "workerId": 1,
  "workerName": "Rajesh Kumar",
  "siteId": 1,
  "siteName": "Greenfield Phase 2",
  "clockInTime": "2026-05-25T08:00:00",
  "clockOutTime": "2026-05-25T18:30:00",
  "totalHoursWorked": 10.50,
  "overtimeHours": 2.50,
  "flagged": false
}
```

#### 3. Get Active Workers (Real-time, served from Redis)
```http
GET /attendance/active

Response (200 OK):
[
  {
    "workerId": 1,
    "workerName": "Rajesh Kumar",
    "designation": "MASON",
    "siteId": 1,
    "siteName": "Greenfield Phase 2",
    "location": "Mumbai",
    "clockInTime": "2026-05-25T08:00:00",
    "phoneNumber": "9876543210"
  },
  {
    "workerId": 2,
    "workerName": "Priya Singh",
    "designation": "ELECTRICIAN",
    "siteId": 1,
    "siteName": "Greenfield Phase 2",
    "location": "Mumbai",
    "clockInTime": "2026-05-25T07:45:00",
    "phoneNumber": "9876543211"
  }
]
```

#### 4. Get Attendance History
```http
GET /attendance/log?workerId=1&from=2026-05-01T00:00:00&to=2026-05-31T23:59:59&page=0&size=20

Response (200 OK):
{
  "content": [
    {
      "id": 1,
      "workerId": 1,
      "workerName": "Rajesh Kumar",
      "siteId": 1,
      "siteName": "Greenfield Phase 2",
      "clockInTime": "2026-05-25T08:00:00",
      "clockOutTime": "2026-05-25T18:30:00",
      "totalHoursWorked": 10.50,
      "overtimeHours": 2.50,
      "flagged": false
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 20,
    "sort": [],
    "offset": 0,
    "paged": true,
    "unpaged": false
  },
  "totalPages": 1,
  "totalElements": 1,
  "last": true,
  "size": 20,
  "number": 0,
  "sort": [],
  "first": true,
  "numberOfElements": 1,
  "empty": false
}
```

### Overtime Endpoints

#### 1. Get Overtime Summary
```http
GET /overtime/summary/1?month=2026-05

Response (200 OK):
{
  "workerId": 1,
  "workerName": "Rajesh Kumar",
  "month": "2026-05",
  "totalOvertimeHours": 12.50,
  "totalPayoutAmount": 1875.00,
  "settlementStatus": "PENDING",
  "entries": [
    {
      "id": 1,
      "overtimeDate": "2026-05-25",
      "overtimeHours": 2.50,
      "overtimeRate": 1.5,
      "amount": 375.00,
      "settlementStatus": "PENDING"
    },
    {
      "id": 2,
      "overtimeDate": "2026-05-26",
      "overtimeHours": 3.00,
      "overtimeRate": 2.0,
      "amount": 900.00,
      "settlementStatus": "PENDING"
    }
  ]
}
```

#### 2. Settle Overtime (All-or-nothing transaction)
```http
POST /overtime/settle/1?month=2026-05

Response (200 OK):
{
  "workerId": 1,
  "workerName": "Rajesh Kumar",
  "month": "2026-05",
  "totalOvertimeHours": 12.50,
  "totalPayoutAmount": 1875.00,
  "settlementStatus": "SETTLED",
  "entries": [
    {
      "id": 1,
      "overtimeDate": "2026-05-25",
      "overtimeHours": 2.50,
      "overtimeRate": 1.5,
      "amount": 375.00,
      "settlementStatus": "SETTLED"
    },
    {
      "id": 2,
      "overtimeDate": "2026-05-26",
      "overtimeHours": 3.00,
      "overtimeRate": 2.0,
      "amount": 900.00,
      "settlementStatus": "SETTLED"
    }
  ]
}
```

### Error Responses

All errors follow consistent format:

```http
400 Bad Request:
{
  "error": "DUPLICATE_CLOCK_IN",
  "message": "Worker is already clocked in at Site: Greenfield Phase 2",
  "timestamp": "2026-05-25T10:30:00Z",
  "status": 400
}

404 Not Found:
{
  "error": "WORKER_NOT_FOUND",
  "message": "Worker not found or inactive",
  "timestamp": "2026-05-25T10:30:00Z",
  "status": 404
}

409 Conflict:
{
  "error": "CANNOT_SETTLE_CURRENT_MONTH",
  "message": "Cannot settle overtime for the current month",
  "timestamp": "2026-05-25T10:30:00Z",
  "status": 409
}
```

---

## Design Decisions

### 1. Schema & Database

- **Normalized Design**: Separate tables for Worker, Site, AttendanceLog, OvertimeEntry
- **Indexes**: Added on frequently queried columns (worker_id, site_id, dates) for performance
- **Constraints**: Check constraints at DB level enforce business rules (flagging, caps)
- **Soft Delete Consideration**: Currently using `active` boolean; can upgrade to soft deletes if needed

### 2. Caching Strategy

- **Redis Hash for Active Workers**: Key `active_workers`, field per worker with TTL 16 hours
  - Why: Site supervisors need real-time visibility; Redis is ~1000x faster than DB
  - Safety: Auto-expiration within 16 hours prevents stale data

- **Graceful Degradation**: If Redis is unavailable, falls back to in-memory cache (ConcurrentMapCacheManager)
  - Why: App must function even if cache infrastructure fails

- **Cache Invalidation**: Worker profile updates invalidate cached entries to prevent stale designations/names

### 3. Overtime Calculation

- **Rate Structure**:
  - First 2 hours overtime: 1.5x wage
  - Overtime beyond 2 hours: 2.0x wage
  - Monthly cap: 60 hours (worker can work more but only 60 paid)

- **Why tiered rates**: Balances labor law compliance with cost control

### 4. Transaction Boundaries

- **Attendance Clock-Out**: Single transaction ensures atomic hours calculation → overtime entry creation
- **Settlement**: Entire worker+month wrapped in one transaction (all-or-nothing)
  - Why: Prevents partial settlement; SMS only sent AFTER successful commit
  - Risk mitigation: If SMS fails, DB changes remain valid; settlement is retryable

### 5. CORS & Security

- **Environment-Specific CORS**: Hardcoding localhost in production is a security risk
  - Solution: All origins externalized to `cors.allowed-origins` config
  - Dev: localhost:3000, Staging: staging frontends, Prod: production domains

- **CORS Processing Order**: Must run BEFORE Spring Security
  - Implemented via `@Bean CorsConfigurationSource` in SecurityFilterChain
  - Why: OPTIONS preflight requests must be allowed before auth checks

### 6. Connection Pooling

- **HikariCP Tuning for Supabase**:
  - `max-lifetime`: 600s (10 min) - must be less than Supabase idle timeout (300s)
  - `connection-timeout`: 20s - prevents indefinite hangs
  - `validation-query`: Checks connection health before handing out
  - `keepalive-time`: 30s - keeps connections warm

- **Why critical for staging/prod**: Supabase silently kills idle connections; poor pooling = connection exhaustion under load

### 7. External API Integration

- **SMS Service**: Implemented as event listener with `@EventListener`
  - Why: Decouples notification from business logic
  - Non-critical: SMS failure doesn't fail settlement
  - Logged for monitoring/retry queues

- **External Wage API** (hypothetical): Fetched BEFORE transaction starts
  - Why: Never hold DB connection while waiting on network I/O

### 8. N+1 Query Prevention

- **@EntityGraph**: AttendanceLog queries use `@EntityGraph(attributePaths = {"worker", "site"})` to ensure single JOIN query
- **Pagination**: Default page size 20, max 100 to prevent dumping entire tables
- **Lazy Loading configs**: Disabled `open-in-view: false` to catch N+1 issues early

---

## Business Rules Implementation

### Clock-In Rules
- ✅ Worker must exist and be active
- ✅ Cannot clock in if already clocked in (no double entry)
- ✅ Clock-in time cannot be in future
- ✅ Site must exist and be active

### Clock-Out Rules
- ✅ Worker must be currently clocked in
- ✅ Auto-flag attendance if total shift exceeds 16 hours

### Overtime Calculation
- ✅ Standard shift = 8 hours
- ✅ Overtime rate: 1.5x for first 2 hours, 2x beyond
- ✅ Monthly cap: 60 hours; excess hours capped automatically

### Settlement Rules
- ✅ Cannot settle current month (only past months)
- ✅ All-or-nothing transaction (no partial state)
- ✅ SMS sent only AFTER successful DB commit
- ✅ Marked entries cannot be re-settled

---

## Things Done Differently (If More Time)

1. **Auditing**: Add `@CreatedBy`, `@LastModifiedBy` to track user actions
2. **Soft Deletes**: Replace `active` boolean with `deleted_at` timestamp for recovery
3. **Rate Management**: External table for wage rate changes over time
4. **Dispute Resolution**: Add `dispute_status` and notes to OvertimeEntry
5. **Bulk Operations**: Support batch clock-in/out (e.g., supervisor clocks in entire squad)
6. **Message Queue**: Decouple SMS via Kafka/RabbitMQ for reliability
7. **Caching Layer 2**: Cache monthly totals to avoid summing 50 entries per query
8. **Rate Limiting**: Add Redis-backed rate limiting (e.g., 100 requests/minute per worker)

---

## Testing

### Unit Tests (Spring Boot Test + Mockito)
```bash
mvn test
```

### Integration Tests
```bash
# Requires PostgreSQL and Redis running
mvn verify
```

### Manual Testing with Curl
See `curl-examples.sh` for complete API testing commands.

---

## AI Tools Used

- **GitHub Copilot**: Code generation and completion for entity classes, repository queries, service logic
- **Claude 3.5 Sonnet**: Schema design review, transaction boundary analysis, error handling patterns

---

## Docker Deployment

```dockerfile
FROM openjdk:17-jdk
COPY target/hrms-backend-1.0.0.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

```bash
docker build -t hrms-backend:latest .
docker run -e DATABASE_URL=... -e REDIS_HOST=... -p 8080:8080 hrms-backend:latest
```

---

## License

Internal use only
