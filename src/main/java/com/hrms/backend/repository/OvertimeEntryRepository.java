package com.hrms.backend.repository;

import com.hrms.backend.entity.OvertimeEntry;
import com.hrms.backend.entity.OvertimeEntry.SettlementStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface OvertimeEntryRepository extends JpaRepository<OvertimeEntry, Long> {

    @Query("SELECT COALESCE(SUM(o.overtimeHours), 0) FROM OvertimeEntry o " +
           "WHERE o.worker.id = :workerId AND YEAR(o.overtimeDate) = :year AND MONTH(o.overtimeDate) = :month")
    BigDecimal sumOvertimeHoursByMonth(@Param("workerId") Long workerId, @Param("year") Integer year, @Param("month") Integer month);

    @Query("SELECT o FROM OvertimeEntry o " +
           "WHERE o.worker.id = :workerId AND YEAR(o.overtimeDate) = :year AND MONTH(o.overtimeDate) = :month")
    List<OvertimeEntry> findByWorkerAndMonth(@Param("workerId") Long workerId, @Param("year") Integer year, @Param("month") Integer month);

    @Query("SELECT COALESCE(SUM(o.amount), 0) FROM OvertimeEntry o " +
           "WHERE o.worker.id = :workerId AND YEAR(o.overtimeDate) = :year AND MONTH(o.overtimeDate) = :month")
    BigDecimal sumAmountByMonth(@Param("workerId") Long workerId, @Param("year") Integer year, @Param("month") Integer month);

    @Query("SELECT o FROM OvertimeEntry o WHERE o.worker.id = :workerId AND YEAR(o.overtimeDate) = :year AND MONTH(o.overtimeDate) = :month AND o.settlementStatus = :status")
    List<OvertimeEntry> findPendingEntriesByMonth(@Param("workerId") Long workerId, @Param("year") Integer year, @Param("month") Integer month, @Param("status") SettlementStatus status);
}
