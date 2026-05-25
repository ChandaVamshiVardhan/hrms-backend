# HRMS Backend - System Architecture & Design

## System Overview

```
┌─────────────────────────────────────────────────────────────────────────┐
│                         Frontend (React)                                 │
│                    localhost:3000 (dev)                                  │
└────────────────────────────────┬────────────────────────────────────────┘
                                  │
                    ┌─────────────┴─────────────┐
                    │ HTTP/CORS                  │
                    │ (fixed by LF-201)          │
                    ▼                            ▼
┌───────────────────────────────────────────────────────────────────────────┐
│                     Spring Boot Backend                                    │
│                    localhost:8080                                         │
│                                                                            │
│  ┌────────────────────────────────────────────────────────────────────┐  │
│  │              REST Controllers                                       │  │
│  │  ┌──────────────────────┐  ┌──────────────────────────────────┐   │  │
│  │  │ AttendanceController │  │    OvertimeController           │   │  │
│  │  │ POST /clock-in       │  │ GET /summary/{worker}/{month}   │   │  │
│  │  │ POST /clock-out      │  │ POST /settle/{worker}/{month}   │   │  │
│  │  │ GET /active          │  │                                  │   │  │
│  │  │ GET /log (paginated) │  │ (Transaction boundary: LF-204)  │   │  │
│  │  └──────────────────────┘  └──────────────────────────────────┘   │  │
│  └────────────────┬──────────────────────────┬──────────────────────┘  │
│                   │                          │                         │
│  ┌────────────────▼──────────────────────────▼──────────────────────┐  │
│  │              Service Layer (@Transactional)                       │  │
│  │  ┌──────────────────────────────┐  ┌───────────────────────────┐ │  │
│  │  │  AttendanceService           │  │ OvertimeService           │ │  │
│  │  │ • Clock-in/out logic         │  │ • OT calculation          │ │  │
│  │  │ • Redis active workers cache │  │ • Settlement (atomic)     │ │  │
│  │  │ • Validation rules           │  │ • Event publishing        │ │  │
│  │  │ • Graceful Redis fallback    │  │ • Monthly cap (60h)       │ │  │
│  │  │   (LF-202)                   │  │   (LF-204)                │ │  │
│  │  └──────────────────────────────┘  └───────────────────────────┘ │  │
│  └────────────────┬──────────────────────────┬──────────────────────┘  │
│                   │                          │                         │
│  ┌────────────────▼──────────────────────────▼──────────────────────┐  │
│  │          Data Access Layer (Repositories)                        │  │
│  │  ┌───────────────────────────────┐  ┌──────────────────────────┐ │  │
│  │  │ AttendanceLogRepository       │  │OvertimeEntryRepository   │ │  │
│  │  │ • @EntityGraph (LF-203)       │  │ • findByWorkerAndMonth()  │ │  │
│  │  │ • findAttendanceHistory()     │  │ • findPendingEntries()    │ │  │
│  │  │ • No N+1 queries              │  │ • sumOvertimeByMonth()    │ │  │
│  │  │ • Pagination-ready (LF-203)   │  │ • sumAmountByMonth()      │ │  │
│  │  └───────────────────────────────┘  └──────────────────────────┘ │  │
│  │                                                                    │  │
│  │  ┌───────────────────────────────┐  ┌──────────────────────────┐ │  │
│  │  │ WorkerRepository              │  │ SiteRepository           │ │  │
│  │  │ • findByIdAndActive()         │  │ • findByIdAndActive()    │ │  │
│  │  └───────────────────────────────┘  └──────────────────────────┘ │  │
│  └────────────────┬──────────────────────────┬──────────────────────┘  │
│                   │                          │                         │
│  ┌────────────────▼──────────────────────────▼──────────────────────┐  │
│  │              Caching Layer (Redis/In-Memory)                     │  │
│  │                          (LF-202)                                │  │
│  │  Redis Hash: "active_workers"                                    │  │
│  │  ├─ worker:1 → {workerId, name, siteId, clockInTime, ...}       │  │
│  │  ├─ worker:2 → {...}                                             │  │
│  │  └─ TTL: 16 hours (auto-cleanup for missed clock-outs)          │  │
│  │                                                                    │  │
│  │  Fallback: ConcurrentMapCacheManager (in-memory) if Redis down   │  │
│  │  CacheErrorHandler catches runtime failures                       │  │
│  └────────────────┬──────────────────────────────────────────────────┘  │
│                   │                                                     │
│  ┌────────────────▼──────────────────────────────────────────────────┐  │
│  │           Event System & Notifications (LF-204)                  │  │
│  │                                                                    │  │
│  │  OvertimeSettledEvent triggered AFTER transaction commits        │  │
│  │  └─→ SmsNotificationService (async listener)                      │  │
│  │       └─→ Send SMS to worker: "₹5,800 settled for May"            │  │
│  │           (Non-critical: failure doesn't rollback settlement)      │  │
│  └────────────────────────────────────────────────────────────────────┘  │
│                                                                            │
└────────────────────────────────┬────────────────────────────────────────┘
                                 │
                ┌────────────────┴────────────────────────┐
                │                                         │
                ▼                                         ▼
        ┌───────────────────┐                    ┌──────────────────┐
        │ PostgreSQL/        │                    │ Redis            │
        │ Supabase           │                    │ Cache Server     │
        │                    │                    │                  │
        │ Tables:            │                    │ Active Workers   │
        │ • workers          │                    │ Cache            │
        │ • sites            │  (LF-205)         │                  │
        │ • attendance_logs  │  (tuned pool)      │ 16-hour TTL     │
        │ • overtime_entries │                    │                  │
        │                    │                    │ (LF-202)        │
        │ Indexes:           │                    │ (fallback)      │
        │ • (worker, date)   │                    │                  │
        │ • (worker, status) │                    └──────────────────┘
        └───────────────────┘
```

---

## Data Flow Example: Worker Clock-In

```
1. FRONTEND SENDS REQUEST
   POST /api/attendance/clock-in
   Header: Origin: http://localhost:3000
   Body: { workerId: 1, siteId: 1 }

2. CORS FILTER (LF-201)
   ✓ Request arrives at Spring
   ✓ CORS filter checks Origin header
   ✓ Allowed origin? (http://localhost:3000 in dev)
   ✓ Allow preflight & actual request
   
3. SECURITY FILTER (LF-201)
   ✓ CORS processed BEFORE Spring Security
   ✓ OPTIONS preflight passes through
   ✓ POST request reaches controller

4. CONTROLLER LAYER
   AttendanceController.clockIn(1, 1)
   
5. SERVICE LAYER (START TRANSACTION)
   @Transactional
   AttendanceService.clockIn()
   
   a) Validate worker exists & active
      → SELECT * FROM workers WHERE id=1 AND active=TRUE
      
   b) Validate site exists & active
      → SELECT * FROM sites WHERE id=1 AND active=TRUE
      
   c) Check no active clock-in already exists
      → SELECT * FROM attendance_logs WHERE worker_id=1 AND clock_out_time IS NULL
      
   d) Create attendance record
      → INSERT INTO attendance_logs (worker_id, site_id, clock_in_time, ...)
      
   e) Add to Redis cache
      redisTemplate.opsForHash().put(
        "active_workers",
        "worker:1",
        { workerId: 1, name: "Rajesh", siteId: 1, clockInTime: "2026-05-25T08:00", ... }
      )
      redisTemplate.expire("active_workers", 16, HOURS)
      
   f) If Redis unavailable (LF-202)
      → Catch RedisConnectionException
      → Log warning
      → Continue (cache miss is non-fatal)

6. RESPONSE
   HTTP 201 Created
   Body: { id: 1, workerId: 1, ... }

7. FRONTEND SHOWS
   "Rajesh Kumar clocked in at Greenfield Phase 2 at 08:00 AM"
```

---

## Data Flow Example: Overtime Settlement (LF-204)

```
1. PAYROLL OPERATOR CLICKS "SETTLE MAY OVERTIME"
   POST /api/overtime/settle/1?month=2026-04

2. CONTROLLER
   OvertimeController.settleOvertime(1, "2026-04")

3. SERVICE (ATOMIC TRANSACTION BEGINS)
   @Transactional  ← CRUCIAL: entire method is one transaction
   public OvertimeSummaryDTO settleOvertime(workerId, month) {
   
   a) Validate worker exists
   b) Validate month is NOT current month (cannot settle May in May)
   
   c) FETCH ALL pending entries for April 2026, worker 1
      → SELECT * FROM overtime_entries
         WHERE worker_id=1 AND EXTRACT(YEAR FROM overtime_date)=2026
         AND EXTRACT(MONTH FROM overtime_date)=4
         AND settlement_status='PENDING'
      Result: [entry1, entry2, ..., entry22]
      
   d) Calculate totals BEFORE modifying anything
      totalAmount = 5800
      totalHours = 22
      
   e) SET ALL entries to SETTLED
      for each entry:
         entry.setSettlementStatus(SETTLED)
      
   f) SAVE ALL entries
      overtimeRepository.saveAll([entry1...entry22])
      → UPDATE overtime_entries SET settlement_status='SETTLED' 
        WHERE id IN (1,2,...,22)
        
      If ANY error occurs at this point:
         ❌ ENTIRE transaction ROLLS BACK
         ❌ NO entries marked SETTLED in database
         ❌ Worker receives NO SMS
         ❌ Payroll operator can safely retry
         
   g) Transaction COMMITS successfully
      ✓ All 22 entries marked SETTLED in database
      ✓ Database now has consistent state
      
   h) PUBLISH event (AFTER commit)
      eventPublisher.publishEvent(
        OvertimeSettledEvent.Payload {
          workerId: 1,
          workerPhone: "9876543210",
          month: "2026-04",
          totalAmount: 5800,
          totalHours: 22
        }
      )
   
   i) EVENT LISTENER (async)
      @EventListener
      SmsNotificationService.handleOvertimeSettlement(event)
      → Send SMS: "Your April overtime of ₹5,800 (22 hours) has been settled"
      → If SMS fails: log error, don't crash (settlement is already done)

4. RESPONSE
   HTTP 200 OK
   Body: {
     workerId: 1,
     month: "2026-04",
     totalAmount: 5800,
     settlementStatus: "SETTLED",
     entries: [
       { overtimeDate: "2026-04-25", hours: 2.5, rate: 1.5, amount: 375, status: SETTLED },
       ...
     ]
   }

5. PAYROLL SEES
   "April settlement complete: ₹5,800 for Rajesh Kumar"
   
6. WORKER RECEIVES SMS (seconds later)
   "Your April overtime of ₹5,800 (22 hours) has been settled."
```

---

## Business Rules Implementation

### Rule 1: Clock-In Prevents Double Entry
```java
Optional<AttendanceLog> existing = 
    attendanceRepository.findActiveClockInByWorkerId(workerId);

if (existing.isPresent()) {
    throw new BusinessException(
        "DUPLICATE_CLOCK_IN",  // ← Error code
        "Worker already clocked in at Site: " + existing.get().getSite().getSiteName(),
        409  // ← Conflict status
    );
}
```

### Rule 2: Overtime Calculation (Tiered Rates)
```
If totalHours <= 8:
   overtimeHours = 0

If 8 < totalHours <= 10:
   overtimeHours = totalHours - 8
   overtimeRate = 1.5x (first 2 hours)
   
If totalHours > 10:
   overtimeHours = totalHours - 8
   firstTwoHours = 2 (at 1.5x)
   remainingHours = (totalHours - 10) (at 2.0x)
   overtimeRate = 2.0x (simplified for this implementation)
   
Example: 10.5 hour shift
   overtimeHours = 2.5
   rate = 2.0x (exceeds 2 hours)
   amount = 2.5 × 2.0 × wage = 2.5 × 2.0 × 500 = ₹2,500
```

### Rule 3: Monthly OT Cap (60 hours)
```java
BigDecimal currentMonthOT = 
    overtimeRepository.sumOvertimeHoursByMonth(workerId, year, month);

BigDecimal newTotal = currentMonthOT.add(overtimeHours);

if (newTotal > 60) {
    // Cap at 60 - only record remaining hours
    overtimeHours = new BigDecimal(60).subtract(currentMonthOT);
    // Worker can work 65 hours in month, but only 60 paid as OT
}
```

### Rule 4: 16-Hour Shift Flag
```java
if (totalHours > 16) {
    attendance.setFlagged(true);
    logger.warn("Attendance {} flagged for review: shift exceeds 16 hours", attendance.getId());
}
// Payroll team manually reviews 16+ hour shifts
```

---

## Technology Decisions & Why

| Layer | Technology | Why |
|-------|-----------|-----|
| **Framework** | Spring Boot 3.2 | Industry standard, ecosystem, monitoring |
| **ORM** | Hibernate JPA | Type-safe queries, entity lifecycle management, N+1 detection |
| **Database** | PostgreSQL on Supabase | ACID transactions, JSON support, built-in security, free tier |
| **Caching** | Redis | Sub-millisecond active worker queries, atomic operations, TTL expiry |
| **HTTP Security** | Spring Security | Pre-CORS filter ordering, OAuth2-ready for future |
| **Connection Pool** | HikariCP | Battle-tested, tunable for Supabase idle timeouts |
| **Event System** | Spring Events | Decoupling, testability, no external message queue needed |
| **Logging** | SLF4J + Logback | Structured logging, environment-specific configs |

---

## Performance Characteristics

### Clock-In Endpoint
- **Query Count**: 3 DB queries + 1 Redis write
  - Validate worker
  - Validate site
  - Check no active clock-in
  - Add to cache hash (atomic)
- **Response Time**: ~250ms (including Redis)
- **Cacheable**: No (side effect: creates record)

### Get Active Workers Endpoint
- **Query Count**: 0 (if Redis hit) or 1 table scan (if Redis miss)
- **Response Time**: ~5ms (Redis hit) or ~200ms (DB fallback)
- **Cacheable**: Yes (serves from Redis hash directly)

### Get Overtime Summary Endpoint
- **Query Count**: 1 monthly aggregation query
- **Response Time**: ~100ms
- **Slow if**: External wage API called inside transaction (LF-205 fix)

### Settle Overtime Endpoint
- **Query Count**: 2 queries (fetch pending + batch update)
- **Response Time**: ~150ms
- **Transaction Time**: <500ms (critical for atomicity)

---

## System Resilience

### What Happens When...

#### Redis Goes Down?
- ✅ Active workers: Falls back to DB query (slower)
- ✅ Clock-in/out: Still works (cache not critical)
- ✅ App continues: In-memory cache compensates
- Auto-recovery when Redis comes back online

#### Database Connection Dies?
- ❌ Requests fail (but gracefully with error response)
- ✅ HikariCP retries with connection validation
- ✅ App doesn't crash, just returns 5xx (correct behavior)

#### External Wage API Times Out?
- ✅ OT summary: Still returns DB data (uses cached/fallback wage)
- ✅ Settlement: Unaffected (wage fetch optional for summary)
- ✅ Only caller blocked by timeout (not all requests)

#### Supabase Idle Connection Kill?
- ✅ HikariCP max-lifetime < idle timeout = connections recycled
- ✅ Keepalive packets keep connections warm
- ✅ Validation queries detect dead connections

---

## The Human Element

### Who Uses This System?

#### Site Supervisor (First Shift)
- Starts day: 40 workers to clock in
- Uses: `/api/attendance/active` to see who's on-site
- Needs: Real-time response (<100ms)
- **Why Redis caching exists**: Fast active worker list

#### Payroll Operator (Month-End)
- Runs: Settlement for all workers
- Needs: Correct overtime amounts, zero partial payments
- **Why transactions matter**: Can't pay 14 workers and skip 8

#### Worker (Off-Shift)
- Gets SMS: "Your April overtime of ₹5,800 settled"
- Trusts: This number based on payroll operator's integrity
- **Why SMS must be sent correctly**: Worker has to plan spending

#### Company Finance
- Monthly costs: ₹500,000+ in overtime payouts
- Needs: Zero discrepancies between DB and payments sent
- **Why auditing matters**: ₹1 error × 1000 workers = ₹1000 problem

---

## Edge Cases Handled

1. **Worker Clocks In, Shifts Internet**
   - Redis entry expires after 16 hours
   - Removed from "active" list
   - Payroll team is alerted to manually clock out

2. **Overtime Settlement Partway Fails**
   - Entry 1-14 OK, entry 15 bad data
   - Entire settlement rollsback
   - Nothing marked SETTLED
   - No SMS sent
   - Payroll operator: "Fix entry 15, retry"

3. **Monthly OT Cap Hit Mid-Shift**
   - Worker has 58 hours pending, clocks shift that would be 3 more
   - Only 2 hours recorded as OT (cap to 60)
   - Worker still clocked out, attendance logged
   - Supervisor notes: "Worker X hit monthly cap on 2026-05-30"

4. **Redis Crashes During Shift**
   - Active workers query returns DB results (slow but accurate)
   - Clock-in continues (cache nice-to-have, not required)
   - Cache automatically repopulated when Redis restarts

---

## Future Enhancements

1. **Dispute Resolution**: Add dispute_reason, approval_workflow for contested OT
2. **Rate Management**: Historical wage rates per worker per month
3. **Bulk Operations**: Manager clocks in entire crew (reduce N requests to 1)
4. **Mobile App**: Native app for workers to enter attendance
5. **Predictive Costing**: ML-based OT forecasting
6. **Audit Logs**: Every settlement logged with approver ID, timestamp
7. **Multi-Currency**: Support rupees, dollars, euros
8. **Geofencing**: GPS validation for clock-in location

---

## Deployment Architecture

```
Internet
   ↓
Load Balancer (HTTPS)
   ↓
┌─────────────────────────────────┐
│ Kubernetes Pod 1 (hrms-backend) │
└─────────────────────────────────┘
                ↓
┌─────────────────────────────────┐
│ Kubernetes Pod 2 (hrms-backend) │ ← Auto-scales on CPU/memory
└─────────────────────────────────┘
                ↓
        ┌───────┴───────┐
        ↓               ↓
    Supabase        Redis Cluster
    PostgreSQL      (managed)
    (managed)
```

---

## Monitoring & Alerts

### Key Metrics
- Clock-in latency: P99 < 500ms
- Active worker cache hit rate: > 95%
- Settlement transaction time: < 500ms
- Redis connection pool utilization: < 80%
- Database connection pool utilization: < 80%
- API error rate: < 0.1%

### Alerts
- ⚠️ Redis unavailable: 5 min
- ⚠️ DB connection pool exhausted: immediate
- ⚠️ Settlement failed (retry needed): immediate
- ⚠️ External wage API slow (>10s): log only (non-critical)
