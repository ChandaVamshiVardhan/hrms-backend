package com.hrms.backend.service;

import com.hrms.backend.dto.ActiveWorkerDTO;
import com.hrms.backend.dto.AttendanceLogDTO;
import com.hrms.backend.entity.AttendanceLog;
import com.hrms.backend.entity.Worker;
import com.hrms.backend.entity.Site;
import com.hrms.backend.exception.BusinessException;
import com.hrms.backend.repository.AttendanceLogRepository;
import com.hrms.backend.repository.WorkerRepository;
import com.hrms.backend.repository.SiteRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Transactional
public class AttendanceService {

    private static final Logger logger = LoggerFactory.getLogger(AttendanceService.class);
    private static final String ACTIVE_WORKERS_KEY = "active_workers";
    private static final long TTL_HOURS = 16;
    private static final BigDecimal STANDARD_SHIFT_HOURS = new BigDecimal("8");
    private static final BigDecimal OT_RATE_1_5X = new BigDecimal("1.5");
    private static final BigDecimal OT_RATE_2X = new BigDecimal("2");
    private static final int OT_CAP_HOURS = 60;
    private static final int EXTRA_OT_THRESHOLD = 2;
    private static final int MAX_SHIFT_HOURS = 16;

    private final AttendanceLogRepository attendanceRepository;
    private final WorkerRepository workerRepository;
    private final SiteRepository siteRepository;
    private final RedisTemplate<String, Object> redisTemplate;
    private final OvertimeService overtimeService;

    public AttendanceService(
        AttendanceLogRepository attendanceRepository,
        WorkerRepository workerRepository,
        SiteRepository siteRepository,
        RedisTemplate<String, Object> redisTemplate,
        OvertimeService overtimeService
    ) {
        this.attendanceRepository = attendanceRepository;
        this.workerRepository = workerRepository;
        this.siteRepository = siteRepository;
        this.redisTemplate = redisTemplate;
        this.overtimeService = overtimeService;
    }

    public AttendanceLogDTO clockIn(Long workerId, Long siteId) {
        // Validate worker exists and is active
        Worker worker = workerRepository.findByIdAndActive(workerId, true)
            .orElseThrow(() -> new BusinessException(
                "WORKER_NOT_FOUND",
                "Worker not found or inactive",
                404
            ));

        // Validate site exists and is active
        Site site = siteRepository.findByIdAndActive(siteId, true)
            .orElseThrow(() -> new BusinessException(
                "SITE_NOT_FOUND",
                "Site not found or inactive",
                404
            ));

        // Check if already clocked in
        Optional<AttendanceLog> existingClockIn = attendanceRepository.findActiveClockInByWorkerId(workerId);
        if (existingClockIn.isPresent()) {
            throw new BusinessException(
                "DUPLICATE_CLOCK_IN",
                "Worker is already clocked in at Site: " + existingClockIn.get().getSite().getSiteName(),
                409
            );
        }

        // Validate clock-in time is not in future
        LocalDateTime clockInTime = LocalDateTime.now();
        if (clockInTime.isAfter(LocalDateTime.now().plusSeconds(5))) {
            throw new BusinessException(
                "INVALID_CLOCK_IN_TIME",
                "Clock-in time cannot be in the future",
                400
            );
        }

        // Create attendance record
        AttendanceLog attendance = AttendanceLog.builder()
            .worker(worker)
            .site(site)
            .clockInTime(clockInTime)
            .flagged(false)
            .build();

        AttendanceLog saved = attendanceRepository.save(attendance);

        // Add to Redis active workers cache with TTL
        addToActiveWorkersCache(worker, site, clockInTime);

        logger.info("Worker {} clocked in at site {}", workerId, siteId);
        return mapToDTO(saved);
    }

    public AttendanceLogDTO clockOut(Long workerId) {
        // Find active clock-in record
        AttendanceLog attendance = attendanceRepository.findActiveClockInByWorkerId(workerId)
            .orElseThrow(() -> new BusinessException(
                "NO_ACTIVE_CLOCK_IN",
                "Worker must clock in before clocking out",
                400
            ));

        LocalDateTime clockOutTime = LocalDateTime.now();
        attendance.setClockOutTime(clockOutTime);

        // Calculate total hours
        BigDecimal totalHours = calculateHoursDifference(attendance.getClockInTime(), clockOutTime);
        attendance.setTotalHoursWorked(totalHours);

        // Check if shift exceeds 16 hours
        if (totalHours.compareTo(new BigDecimal(MAX_SHIFT_HOURS)) > 0) {
            attendance.setFlagged(true);
            logger.warn("Attendance record {} flagged for review: shift exceeds 16 hours", attendance.getId());
        }

        // Calculate overtime
        BigDecimal overtimeHours = calculateOvertimeHours(totalHours);
        attendance.setOvertimeHours(overtimeHours);

        AttendanceLog saved = attendanceRepository.save(attendance);

        // Create overtime entries if overtime exists
        if (overtimeHours.compareTo(BigDecimal.ZERO) > 0) {
            overtimeService.createOvertimeEntry(saved, overtimeHours);
        }

        // Remove from Redis active workers cache
        removeFromActiveWorkersCache(workerId);

        logger.info("Worker {} clocked out from site {}", workerId, attendance.getSite().getId());
        return mapToDTO(saved);
    }

    @Transactional(readOnly = true)
    public List<ActiveWorkerDTO> getActiveWorkers() {
        // First try to get from Redis
        if (redisTemplate != null) {
            try {
                Map<Object, Object> activeWorkers = redisTemplate.opsForHash().getAll(ACTIVE_WORKERS_KEY);
                if (!activeWorkers.isEmpty()) {
                    return mapActiveWorkersFromRedis(activeWorkers);
                }
            } catch (Exception ex) {
                logger.warn("Failed to fetch active workers from Redis, falling back to database: {}", ex.getMessage());
            }
        }

        // Fallback: fetch from database
        return fetchActiveWorkersFromDatabase();
    }

    @Transactional(readOnly = true)
    public Page<AttendanceLogDTO> getAttendanceHistory(Long workerId, LocalDateTime startDate, LocalDateTime endDate, Pageable pageable) {
        // Validate worker exists
        workerRepository.findByIdAndActive(workerId, true)
            .orElseThrow(() -> new BusinessException(
                "WORKER_NOT_FOUND",
                "Worker not found or inactive",
                404
            ));

        Page<AttendanceLog> logs = attendanceRepository.findAttendanceHistory(workerId, startDate, endDate, pageable);
        return logs.map(this::mapToDTO);
    }

    private void addToActiveWorkersCache(Worker worker, Site site, LocalDateTime clockInTime) {
        if (redisTemplate == null) {
            logger.debug("Redis not available, skipping cache update");
            return;
        }

        try {
            String cacheKey = "worker:" + worker.getId();
            ActiveWorkerDTO dto = ActiveWorkerDTO.builder()
                .workerId(worker.getId())
                .workerName(worker.getName())
                .designation(worker.getDesignation())
                .siteId(site.getId())
                .siteName(site.getSiteName())
                .location(site.getLocation())
                .clockInTime(clockInTime)
                .phoneNumber(worker.getPhone())
                .build();

            redisTemplate.opsForHash().put(ACTIVE_WORKERS_KEY, cacheKey, dto);
            redisTemplate.expire(ACTIVE_WORKERS_KEY, TTL_HOURS, TimeUnit.HOURS);

            logger.debug("Added worker {} to active cache", worker.getId());
        } catch (Exception ex) {
            logger.warn("Failed to add worker to active cache: {}", ex.getMessage());
            // Non-fatal error, continue without cache
        }
    }

    private void removeFromActiveWorkersCache(Long workerId) {
        if (redisTemplate == null) {
            return;
        }

        try {
            String cacheKey = "worker:" + workerId;
            redisTemplate.opsForHash().delete(ACTIVE_WORKERS_KEY, cacheKey);
            logger.debug("Removed worker {} from active cache", workerId);
        } catch (Exception ex) {
            logger.warn("Failed to remove worker from active cache: {}", ex.getMessage());
        }
    }

    private List<ActiveWorkerDTO> mapActiveWorkersFromRedis(Map<Object, Object> activeWorkers) {
        return activeWorkers.values().stream()
            .map(obj -> (ActiveWorkerDTO) obj)
            .collect(Collectors.toList());
    }

    private List<ActiveWorkerDTO> fetchActiveWorkersFromDatabase() {
        List<AttendanceLog> activeLogs = attendanceRepository.findAll().stream()
            .filter(a -> a.getClockOutTime() == null)
            .collect(Collectors.toList());

        return activeLogs.stream()
            .map(attendance -> ActiveWorkerDTO.builder()
                .workerId(attendance.getWorker().getId())
                .workerName(attendance.getWorker().getName())
                .designation(attendance.getWorker().getDesignation())
                .siteId(attendance.getSite().getId())
                .siteName(attendance.getSite().getSiteName())
                .location(attendance.getSite().getLocation())
                .clockInTime(attendance.getClockInTime())
                .phoneNumber(attendance.getWorker().getPhone())
                .build())
            .collect(Collectors.toList());
    }

    private BigDecimal calculateHoursDifference(LocalDateTime clockIn, LocalDateTime clockOut) {
        long minutes = java.time.temporal.ChronoUnit.MINUTES.between(clockIn, clockOut);
        return new BigDecimal(minutes).divide(new BigDecimal("60"), 2, java.math.RoundingMode.HALF_UP);
    }

    private BigDecimal calculateOvertimeHours(BigDecimal totalHours) {
        if (totalHours.compareTo(STANDARD_SHIFT_HOURS) <= 0) {
            return BigDecimal.ZERO;
        }
        return totalHours.subtract(STANDARD_SHIFT_HOURS);
    }

    private AttendanceLogDTO mapToDTO(AttendanceLog attendance) {
        return AttendanceLogDTO.builder()
            .id(attendance.getId())
            .workerId(attendance.getWorker().getId())
            .workerName(attendance.getWorker().getName())
            .siteId(attendance.getSite().getId())
            .siteName(attendance.getSite().getSiteName())
            .clockInTime(attendance.getClockInTime())
            .clockOutTime(attendance.getClockOutTime())
            .totalHoursWorked(attendance.getTotalHoursWorked())
            .overtimeHours(attendance.getOvertimeHours())
            .flagged(attendance.getFlagged())
            .build();
    }
}
