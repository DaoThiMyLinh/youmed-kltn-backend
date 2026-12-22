package com.youmed.controller;

import com.youmed.dto.request.DoctorScheduleRequest;
import com.youmed.dto.request.DoctorScheduleRangeRequest;
import com.youmed.dto.request.LeaveScheduleRequest;
import com.youmed.dto.request.LeaveScheduleRangeRequest;
import com.youmed.dto.response.DoctorScheduleResponse;
import com.youmed.dto.response.DoctorScheduleRangeResponse;
import com.youmed.dto.response.LeaveScheduleRangeResponse;
import com.youmed.dto.response.TimeSlotResponse;
import com.youmed.service.DoctorScheduleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DoctorScheduleController {

    private final DoctorScheduleService doctorScheduleService;

    @PostMapping("/doctor-schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public DoctorScheduleResponse createSchedule(@Valid @RequestBody DoctorScheduleRequest request) {
        return doctorScheduleService.createSchedule(request);
    }

    @PostMapping("/doctor-schedules/range")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public DoctorScheduleRangeResponse createScheduleRange(@Valid @RequestBody DoctorScheduleRangeRequest request) {
        return doctorScheduleService.createScheduleRange(request);
    }

    @GetMapping("/doctor-schedules/doctor/{doctorId:\\d+}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public List<DoctorScheduleResponse> getSchedulesByDoctor(@PathVariable Long doctorId) {
        return doctorScheduleService.getSchedulesByDoctor(doctorId);
    }

    @DeleteMapping("/doctor-schedules/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public void deleteSchedule(@PathVariable Long id) {
        doctorScheduleService.deleteSchedule(id);
    }

    @PostMapping("/doctor-schedules/{id:\\d+}/leave-request")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public DoctorScheduleResponse requestLeave(
            @PathVariable Long id,
            @Valid @RequestBody LeaveScheduleRequest request) {
        return doctorScheduleService.requestLeave(id, request);
    }

    @PostMapping("/doctor-schedules/leave-request-range")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public LeaveScheduleRangeResponse requestLeaveRange(
            @Valid @RequestBody LeaveScheduleRangeRequest request) {
        return doctorScheduleService.requestLeaveRange(request);
    }

    @PostMapping("/doctor-schedules/{id:\\d+}/cancel-leave-request")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    public DoctorScheduleResponse cancelLeaveRequest(@PathVariable Long id) {
        return doctorScheduleService.cancelLeaveRequest(id);
    }

    @GetMapping("/doctors/{doctorId}/slots")
    public List<TimeSlotResponse> getSlotsByDoctorAndDate(
            @PathVariable Long doctorId,
            @RequestParam LocalDate date) {
        return doctorScheduleService.getSlotsByDoctorAndDate(doctorId, date);
    }
}
