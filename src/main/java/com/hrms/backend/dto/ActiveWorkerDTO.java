package com.hrms.backend.dto;

import com.hrms.backend.entity.Worker;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActiveWorkerDTO {
    private Long workerId;
    private String workerName;
    private Worker.Designation designation;
    private Long siteId;
    private String siteName;
    private String location;
    private LocalDateTime clockInTime;
    private String phoneNumber;
}
