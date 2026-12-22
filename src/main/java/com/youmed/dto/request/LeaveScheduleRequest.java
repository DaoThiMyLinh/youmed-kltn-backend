package com.youmed.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LeaveScheduleRequest {

    @NotBlank(message = "Vui lòng nhập lý do xin nghỉ đột xuất")
    private String reason;
}
