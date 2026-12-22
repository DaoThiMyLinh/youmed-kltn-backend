package com.youmed.service;

import com.youmed.dto.request.DoctorScheduleRequest;
import com.youmed.dto.request.DoctorScheduleRangeRequest;
import com.youmed.dto.request.LeaveScheduleRequest;
import com.youmed.dto.request.LeaveScheduleRangeRequest;
import com.youmed.dto.response.DoctorScheduleResponse;
import com.youmed.dto.response.DoctorScheduleRangeResponse;
import com.youmed.dto.response.LeaveScheduleRangeResponse;
import com.youmed.dto.response.TimeSlotResponse;

import java.time.LocalDate;
import java.util.List;

public interface DoctorScheduleService {
    DoctorScheduleResponse createSchedule(DoctorScheduleRequest request);
    DoctorScheduleRangeResponse createScheduleRange(DoctorScheduleRangeRequest request);
    List<DoctorScheduleResponse> getSchedulesByDoctor(Long doctorId);
    void deleteSchedule(Long id);
    DoctorScheduleResponse requestLeave(Long scheduleId, LeaveScheduleRequest request);
    LeaveScheduleRangeResponse requestLeaveRange(LeaveScheduleRangeRequest request);
    DoctorScheduleResponse cancelLeaveRequest(Long scheduleId);
    List<TimeSlotResponse> getSlotsByDoctorAndDate(Long doctorId, LocalDate date);
}
