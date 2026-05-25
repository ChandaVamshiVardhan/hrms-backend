package com.hrms.backend.controller;

import com.hrms.backend.dto.*;
import com.hrms.backend.service.AttendanceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/clock-in")
    public ResponseEntity<AttendanceLogDTO> clockIn(@RequestBody ClockInRequest request) {
        AttendanceLogDTO result = attendanceService.clockIn(request.getWorkerId(), request.getSiteId());
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/clock-out")
    public ResponseEntity<AttendanceLogDTO> clockOut(@RequestBody ClockOutRequest request) {
        AttendanceLogDTO result = attendanceService.clockOut(request.getWorkerId());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/active")
    public ResponseEntity<List<ActiveWorkerDTO>> getActiveWorkers() {
        List<ActiveWorkerDTO> result = attendanceService.getActiveWorkers();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/log")
    public ResponseEntity<Page<AttendanceLogDTO>> getAttendanceLog(
            @RequestParam Long workerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            Pageable pageable) {
        Page<AttendanceLogDTO> result = attendanceService.getAttendanceHistory(workerId, from, to, pageable);
        return ResponseEntity.ok(result);
    }
}
