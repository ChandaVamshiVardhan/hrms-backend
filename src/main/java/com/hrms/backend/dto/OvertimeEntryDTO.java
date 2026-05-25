package com.hrms.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OvertimeEntryDTO {
    private Long id;
    private LocalDate overtimeDate;
    private BigDecimal overtimeHours;
    private BigDecimal overtimeRate;
    private BigDecimal amount;
    private String settlementStatus;
}
