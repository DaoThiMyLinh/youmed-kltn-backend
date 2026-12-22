package com.youmed.service;

import com.youmed.dto.request.RejectScheduleRequest;
import com.youmed.dto.response.DoctorResponse;
import com.youmed.dto.response.DoctorScheduleResponse;
import java.util.List;

public interface DepartmentManagerService {
    List<DoctorResponse> getManagedDoctors();
    List<DoctorScheduleResponse> getManagedSchedules();
    DoctorScheduleResponse approveSchedule(Long scheduleId);
    DoctorScheduleResponse rejectSchedule(Long scheduleId, RejectScheduleRequest request);
    DoctorScheduleResponse approveLeave(Long scheduleId);
    DoctorScheduleResponse rejectLeave(Long scheduleId, RejectScheduleRequest request);
    List<DoctorScheduleResponse> batchApproveSchedules(List<Long> scheduleIds);
    List<DoctorScheduleResponse> batchRejectSchedules(List<Long> scheduleIds, String reason);
    List<DoctorScheduleResponse> batchApproveLeave(List<Long> scheduleIds);
    List<DoctorScheduleResponse> batchRejectLeave(List<Long> scheduleIds, String reason);
}
