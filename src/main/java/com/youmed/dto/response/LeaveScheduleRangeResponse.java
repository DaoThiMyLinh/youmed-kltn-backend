package com.youmed.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class LeaveScheduleRangeResponse {
    private String message;
    private List<LocalDate> requestedDates;
    private List<LocalDate> skippedDates;
    private int affectedAppointmentsCount;
}
