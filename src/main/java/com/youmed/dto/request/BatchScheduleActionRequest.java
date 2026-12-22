package com.youmed.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BatchScheduleActionRequest {

    @NotEmpty(message = "Danh sách lịch làm việc không được để trống")
    private List<Long> scheduleIds;
}
