package com.hrms.backend.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

public class OvertimeSettledEvent {
    
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Payload {
        private Long workerId;
        private String workerPhone;
        private String workerName;
        private String month;
        private BigDecimal totalAmount;
        private BigDecimal totalOvertimeHours;
    }
}
