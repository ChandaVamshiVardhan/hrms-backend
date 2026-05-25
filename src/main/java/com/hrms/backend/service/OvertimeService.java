package com.hrms.backend.service;

import com.hrms.backend.dto.OvertimeEntryDTO;
import com.hrms.backend.dto.OvertimeSummaryDTO;
import com.hrms.backend.entity.*;
import com.hrms.backend.exception.BusinessException;
import com.hrms.backend.repository.OvertimeEntryRepository;
import com.hrms.backend.repository.WorkerRepository;
import com.hrms.backend.event.OvertimeSettledEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class OvertimeService {

    private static final Logger logger = LoggerFactory.getLogger(OvertimeService.class);
    private static final BigDecimal OT_RATE_1_5X = new BigDecimal("1.5");
    private static final BigDecimal OT_RATE_2X = new BigDecimal("2");
    private static final int EXTRA_OT_THRESHOLD = 2;
    private static final int MONTHLY_CAP = 60;

    private final OvertimeEntryRepository overtimeRepository;
    private final WorkerRepository workerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public OvertimeService(
        OvertimeEntryRepository overtimeRepository,
        WorkerRepository workerRepository,
        ApplicationEventPublisher eventPublisher
    ) {
        this.overtimeRepository = overtimeRepository;
        this.workerRepository = workerRepository;
        this.eventPublisher = eventPublisher;
    }

    public void createOvertimeEntry(AttendanceLog attendance, BigDecimal overtimeHours) {
        Worker worker = attendance.getWorker();
        LocalDate attendanceDate = attendance.getClockInTime().toLocalDate();
        int year = attendanceDate.getYear();
        int month = attendanceDate.getMonthValue();

        // Fetch current month's overtime total
        BigDecimal currentMonthOT = overtimeRepository.sumOvertimeHoursByMonth(worker.getId(), year, month);
        BigDecimal newMonthTotal = currentMonthOT.add(overtimeHours);

        // Check monthly cap and cap overtime if necessary
        BigDecimal finalOvertimeHours = overtimeHours;
        if (newMonthTotal.compareTo(new BigDecimal(MONTHLY_CAP)) > 0) {
            finalOvertimeHours = new BigDecimal(MONTHLY_CAP).subtract(currentMonthOT);
            logger.warn("Worker {} reached monthly OT cap. Recording {} hours instead of {}", 
                worker.getId(), finalOvertimeHours, overtimeHours);
        }

        // Only create entry if there's remaining overtime to record
        if (finalOvertimeHours.compareTo(BigDecimal.ZERO) > 0) {
            // Calculate overtime rate and amount
            BigDecimal otRate = calculateOvertimeRate(finalOvertimeHours);
            BigDecimal amount = finalOvertimeHours.multiply(otRate).multiply(worker.getDailyWageRate());

            OvertimeEntry entry = OvertimeEntry.builder()
                .worker(worker)
                .attendanceLog(attendance)
                .overtimeDate(attendanceDate)
                .overtimeHours(finalOvertimeHours)
                .overtimeRate(otRate)
                .amount(amount)
                .settlementStatus(OvertimeEntry.SettlementStatus.PENDING)
                .build();

            overtimeRepository.save(entry);
            logger.info("Created overtime entry for worker {} with {} hours at rate {}", 
                worker.getId(), finalOvertimeHours, otRate);
        }
    }

    @Transactional(readOnly = true)
    public OvertimeSummaryDTO getOvertimeSummary(Long workerId, String month) {
        // Validate worker exists
        Worker worker = workerRepository.findById(workerId)
            .orElseThrow(() -> new BusinessException(
                "WORKER_NOT_FOUND",
                "Worker not found",
                404
            ));

        // Parse month (YYYY-MM)
        YearMonth yearMonth = YearMonth.parse(month);
        int year = yearMonth.getYear();
        int monthValue = yearMonth.getMonthValue();

        // Fetch all entries for the month
        List<OvertimeEntry> entries = overtimeRepository.findByWorkerAndMonth(workerId, year, monthValue);

        // Calculate totals
        BigDecimal totalOvertimeHours = entries.stream()
            .map(OvertimeEntry::getOvertimeHours)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalPayoutAmount = entries.stream()
            .map(OvertimeEntry::getAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Check settlement status (all settled or all pending or mixed)
        long settledCount = entries.stream()
            .filter(e -> e.getSettlementStatus() == OvertimeEntry.SettlementStatus.SETTLED)
            .count();

        String settlementStatus = "PENDING";
        if (settledCount == entries.size() && !entries.isEmpty()) {
            settlementStatus = "SETTLED";
        } else if (settledCount > 0) {
            settlementStatus = "PARTIAL";
        }

        // Map to DTOs
        List<OvertimeEntryDTO> entryDTOs = entries.stream()
            .map(this::mapToDTO)
            .collect(Collectors.toList());

        return OvertimeSummaryDTO.builder()
            .workerId(workerId)
            .workerName(worker.getName())
            .month(month)
            .totalOvertimeHours(totalOvertimeHours)
            .totalPayoutAmount(totalPayoutAmount)
            .settlementStatus(settlementStatus)
            .entries(entryDTOs)
            .build();
    }

    public OvertimeSummaryDTO settleOvertime(Long workerId, String month) {
        // Validate worker exists
        Worker worker = workerRepository.findById(workerId)
            .orElseThrow(() -> new BusinessException(
                "WORKER_NOT_FOUND",
                "Worker not found",
                404
            ));

        // Parse month (YYYY-MM)
        YearMonth yearMonth = YearMonth.parse(month);
        int year = yearMonth.getYear();
        int monthValue = yearMonth.getMonthValue();

        // Cannot settle current month
        YearMonth currentMonth = YearMonth.now();
        if (yearMonth.equals(currentMonth)) {
            throw new BusinessException(
                "CANNOT_SETTLE_CURRENT_MONTH",
                "Cannot settle overtime for the current month",
                400
            );
        }

        // Fetch pending entries for the month (all-or-nothing transaction)
        List<OvertimeEntry> pendingEntries = overtimeRepository.findPendingEntriesByMonth(
            workerId, year, monthValue, 
            OvertimeEntry.SettlementStatus.PENDING
        );

        if (pendingEntries.isEmpty()) {
            throw new BusinessException(
                "NO_PENDING_OVERTIME",
                "No pending overtime entries found for settlement",
                404
            );
        }

        // Mark all as settled within this transaction
        BigDecimal totalAmount = BigDecimal.ZERO;
        BigDecimal totalHours = BigDecimal.ZERO;

        for (OvertimeEntry entry : pendingEntries) {
            entry.setSettlementStatus(OvertimeEntry.SettlementStatus.SETTLED);
            totalAmount = totalAmount.add(entry.getAmount());
            totalHours = totalHours.add(entry.getOvertimeHours());
        }

        overtimeRepository.saveAll(pendingEntries);
        
        logger.info("Settled overtime for worker {} for month {}: {} hours, ₹{}", 
            workerId, month, totalHours, totalAmount);

        // Publish event AFTER successful transaction commit
        // This ensures SMS is only sent if DB changes succeeded
        publishSettlementEvent(worker, month, totalAmount, totalHours);

        // Return updated summary
        return getOvertimeSummary(workerId, month);
    }

    private void publishSettlementEvent(Worker worker, String month, BigDecimal totalAmount, BigDecimal totalHours) {
        OvertimeSettledEvent.Payload payload = OvertimeSettledEvent.Payload.builder()
            .workerId(worker.getId())
            .workerPhone(worker.getPhone())
            .workerName(worker.getName())
            .month(month)
            .totalAmount(totalAmount)
            .totalOvertimeHours(totalHours)
            .build();

        // Wrap in a custom Spring event
        org.springframework.context.ApplicationEvent event = new org.springframework.context.ApplicationEvent(payload) {};
        eventPublisher.publishEvent(event);
    }

    private BigDecimal calculateOvertimeRate(BigDecimal overtimeHours) {
        // First 2 hours at 1.5x, beyond that at 2x
        if (overtimeHours.compareTo(new BigDecimal(EXTRA_OT_THRESHOLD)) <= 0) {
            return OT_RATE_1_5X;
        } else {
            // For simplicity, use 2x rate if exceeds 2 hours
            // In real scenario, could calculate weighted average
            return OT_RATE_2X;
        }
    }

    private OvertimeEntryDTO mapToDTO(OvertimeEntry entry) {
        return OvertimeEntryDTO.builder()
            .id(entry.getId())
            .overtimeDate(entry.getOvertimeDate())
            .overtimeHours(entry.getOvertimeHours())
            .overtimeRate(entry.getOvertimeRate())
            .amount(entry.getAmount())
            .settlementStatus(entry.getSettlementStatus().toString())
            .build();
    }
}
