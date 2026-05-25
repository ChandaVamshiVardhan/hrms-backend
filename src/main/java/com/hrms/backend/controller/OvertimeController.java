package com.hrms.backend.controller;

import com.hrms.backend.dto.OvertimeSummaryDTO;
import com.hrms.backend.service.OvertimeService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/overtime")
public class OvertimeController {

    private final OvertimeService overtimeService;

    public OvertimeController(OvertimeService overtimeService) {
        this.overtimeService = overtimeService;
    }

    @GetMapping("/summary/{workerId}")
    public ResponseEntity<OvertimeSummaryDTO> getOvertimeSummary(
            @PathVariable Long workerId,
            @RequestParam String month) {
        OvertimeSummaryDTO result = overtimeService.getOvertimeSummary(workerId, month);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/settle/{workerId}")
    public ResponseEntity<OvertimeSummaryDTO> settleOvertime(
            @PathVariable Long workerId,
            @RequestParam String month) {
        OvertimeSummaryDTO result = overtimeService.settleOvertime(workerId, month);
        return ResponseEntity.status(HttpStatus.OK).body(result);
    }
}
