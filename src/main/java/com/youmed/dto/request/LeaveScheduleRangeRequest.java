package com.youmed.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class LeaveScheduleRangeRequest {

    @NotNull(message = "Doctor ID is required")
    private Long doctorId;

    // Optional when specific non-consecutive dates are provided
    private LocalDate startDate;

    // Optional when specific non-consecutive dates are provided
    private LocalDate endDate;

    // Optional explicit list of dates (supports both consecutive and non-consecutive leave days)
    private List<LocalDate> dates;

    @NotBlank(message = "Vui lòng nhập lý do xin nghỉ đột xuất")
    private String reason;
}
