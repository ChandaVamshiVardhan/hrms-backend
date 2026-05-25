package com.hrms.backend.repository;

import com.hrms.backend.entity.AttendanceLog;
import com.hrms.backend.entity.Worker;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface AttendanceLogRepository extends JpaRepository<AttendanceLog, Long> {
    
    @Query("SELECT a FROM AttendanceLog a WHERE a.worker.id = :workerId AND a.clockOutTime IS NULL")
    Optional<AttendanceLog> findActiveClockInByWorkerId(@Param("workerId") Long workerId);

    @EntityGraph(attributePaths = {"worker", "site"})
    @Query("SELECT a FROM AttendanceLog a WHERE a.worker.id = :workerId AND a.clockInTime >= :startDate AND a.clockInTime < :endDate ORDER BY a.clockInTime DESC")
    Page<AttendanceLog> findAttendanceHistory(
        @Param("workerId") Long workerId,
        @Param("startDate") LocalDateTime startDate,
        @Param("endDate") LocalDateTime endDate,
        Pageable pageable
    );

    @Query("SELECT COUNT(a) FROM AttendanceLog a WHERE a.worker.id = :workerId AND a.clockOutTime IS NULL")
    Long countActiveClockIns(@Param("workerId") Long workerId);
}
