package com.youmed.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BatchRejectScheduleRequest {

    @NotEmpty(message = "Danh sách lịch làm việc không được để trống")
    private List<Long> scheduleIds;

    @NotBlank(message = "Lý do từ chối không được để trống")
    private String reason;
}
