package com.youmed.service.impl;

import com.youmed.dto.request.RejectScheduleRequest;
import com.youmed.dto.response.DoctorResponse;
import com.youmed.dto.response.DoctorScheduleResponse;
import com.youmed.dto.response.SpecialtyResponse;
import com.youmed.entity.Appointment;
import com.youmed.entity.Doctor;
import com.youmed.entity.DoctorSchedule;
import com.youmed.entity.Specialty;
import com.youmed.entity.TimeSlot;
import com.youmed.entity.User;
import com.youmed.enums.AppointmentStatus;
import com.youmed.enums.Role;
import com.youmed.enums.ScheduleStatus;
import com.youmed.exception.BadRequestException;
import com.youmed.exception.ResourceNotFoundException;
import com.youmed.repository.AppointmentRepository;
import com.youmed.repository.DoctorRepository;
import com.youmed.repository.DoctorScheduleRepository;
import com.youmed.repository.SpecialtyRepository;
import com.youmed.repository.TimeSlotRepository;
import com.youmed.repository.UserRepository;
import com.youmed.service.DepartmentManagerService;
import com.youmed.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DepartmentManagerServiceImpl implements DepartmentManagerService {

    private final UserRepository userRepository;
    private final SpecialtyRepository specialtyRepository;
    private final DoctorRepository doctorRepository;
    private final DoctorScheduleRepository doctorScheduleRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final AppointmentRepository appointmentRepository;
    private final EmailService emailService;

    private User getCurrentManager() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.getRole() != Role.DEPARTMENT_MANAGER) {
            throw new AccessDeniedException("User is not a department manager");
        }
        return user;
    }

    private Specialty getManagedSpecialty() {
        User manager = getCurrentManager();
        return specialtyRepository.findByManagerId(manager.getId())
                .orElseThrow(() -> new AccessDeniedException("Manager is not assigned to any specialty"));
    }

    @Override
    public List<DoctorResponse> getManagedDoctors() {
        Specialty specialty = getManagedSpecialty();
        return doctorRepository.findBySpecialtyId(specialty.getId()).stream()
                .map(this::mapToDoctorResponse)
                .collect(Collectors.toList());
    }

    @Override
    public List<DoctorScheduleResponse> getManagedSchedules() {
        Specialty specialty = getManagedSpecialty();
        return doctorScheduleRepository.findByDoctor_Specialty_Id(specialty.getId()).stream()
                .map(this::mapToScheduleResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public DoctorScheduleResponse approveSchedule(Long scheduleId) {
        Specialty specialty = getManagedSpecialty();

        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        if (schedule.getDoctor().getSpecialty() == null || !schedule.getDoctor().getSpecialty().getId().equals(specialty.getId())) {
            throw new AccessDeniedException("Cannot approve schedule for a doctor outside your specialty");
        }

        if (schedule.getStatus() != ScheduleStatus.PENDING) {
            throw new BadRequestException("Schedule is not in PENDING state");
        }

        schedule.setStatus(ScheduleStatus.APPROVED);
        schedule.setRejectionReason(null);
        return mapToScheduleResponse(doctorScheduleRepository.save(schedule));
    }

    @Override
    @Transactional
    public DoctorScheduleResponse rejectSchedule(Long scheduleId, RejectScheduleRequest request) {
        Specialty specialty = getManagedSpecialty();

        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        if (schedule.getDoctor().getSpecialty() == null || !schedule.getDoctor().getSpecialty().getId().equals(specialty.getId())) {
            throw new AccessDeniedException("Cannot reject schedule for a doctor outside your specialty");
        }

        if (schedule.getStatus() != ScheduleStatus.PENDING) {
            throw new BadRequestException("Schedule is not in PENDING state");
        }

        schedule.setStatus(ScheduleStatus.REJECTED);
        schedule.setRejectionReason(request.getReason().trim());
        return mapToScheduleResponse(doctorScheduleRepository.save(schedule));
    }

    @Override
    @Transactional
    public DoctorScheduleResponse approveLeave(Long scheduleId) {
        Specialty specialty = getManagedSpecialty();

        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        if (schedule.getDoctor().getSpecialty() == null || !schedule.getDoctor().getSpecialty().getId().equals(specialty.getId())) {
            throw new AccessDeniedException("Cannot approve leave for a doctor outside your specialty");
        }

        if (schedule.getStatus() != ScheduleStatus.LEAVE_REQUESTED) {
            throw new BadRequestException("Lịch làm việc này không có yêu cầu xin nghỉ đang chờ duyệt");
        }

        List<TimeSlot> slots = timeSlotRepository != null
                ? timeSlotRepository.findByDoctorScheduleId(scheduleId)
                : List.of();

        boolean hasStartedOrCompleted = slots.stream()
                .map(TimeSlot::getAppointment)
                .filter(apt -> apt != null && apt.getStatus() != null)
                .anyMatch(apt -> apt.getStatus() == AppointmentStatus.CHECKED_IN
                        || apt.getStatus() == AppointmentStatus.IN_PROGRESS
                        || apt.getStatus() == AppointmentStatus.COMPLETED);

        if (hasStartedOrCompleted) {
            throw new BadRequestException("Không thể duyệt nghỉ vì ngày làm việc này đã có bệnh nhân được tiếp nhận hoặc đang/đã khám");
        }

        List<Appointment> cancelledAppointments = new ArrayList<>();
        for (TimeSlot slot : slots) {
            Appointment apt = slot.getAppointment();
            if (apt != null && (apt.getStatus() == AppointmentStatus.PENDING || apt.getStatus() == AppointmentStatus.CONFIRMED)) {
                apt.setStatus(AppointmentStatus.CANCELLED);
                apt.setTimeSlot(null);
                if (appointmentRepository != null) {
                    appointmentRepository.save(apt);
                }
                cancelledAppointments.add(apt);
                slot.setAppointment(null);
                slot.setBooked(false);
            }
            slot.setActive(false);
            if (timeSlotRepository != null) {
                timeSlotRepository.save(slot);
            }
        }

        schedule.setStatus(ScheduleStatus.CANCELLED);
        schedule.setActive(false);
        schedule.setRejectionReason(null);
        DoctorSchedule saved = doctorScheduleRepository.save(schedule);

        // Notify affected patients by email (best-effort, non-blocking for transaction)
        if (emailService != null && !cancelledAppointments.isEmpty()) {
            DateTimeFormatter dtf = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");
            String doctorName = schedule.getDoctor().getUser().getFullName();
            for (Appointment apt : cancelledAppointments) {
                if (apt.getPatient() != null && apt.getPatient().getEmail() != null) {
                    String timeStr = apt.getAppointmentTime() != null ? apt.getAppointmentTime().format(dtf) : schedule.getWorkingDate().toString();
                    emailService.sendAppointmentCancelledByDoctorLeaveEmail(
                            apt.getPatient().getEmail(),
                            apt.getPatient().getFullName(),
                            doctorName,
                            timeStr,
                            schedule.getLeaveReason()
                    );
                }
            }
        }

        return mapToScheduleResponse(saved);
    }

    @Override
    @Transactional
    public DoctorScheduleResponse rejectLeave(Long scheduleId, RejectScheduleRequest request) {
        Specialty specialty = getManagedSpecialty();

        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        if (schedule.getDoctor().getSpecialty() == null || !schedule.getDoctor().getSpecialty().getId().equals(specialty.getId())) {
            throw new AccessDeniedException("Cannot reject leave for a doctor outside your specialty");
        }

        if (schedule.getStatus() != ScheduleStatus.LEAVE_REQUESTED) {
            throw new BadRequestException("Lịch làm việc này không có yêu cầu xin nghỉ đang chờ duyệt");
        }

        schedule.setStatus(ScheduleStatus.APPROVED);
        schedule.setRejectionReason(request.getReason().trim());
        return mapToScheduleResponse(doctorScheduleRepository.save(schedule));
    }

    @Override
    @Transactional
    public List<DoctorScheduleResponse> batchApproveSchedules(List<Long> scheduleIds) {
        List<DoctorScheduleResponse> results = new ArrayList<>();
        for (Long id : scheduleIds) {
            results.add(approveSchedule(id));
        }
        return results;
    }

    @Override
    @Transactional
    public List<DoctorScheduleResponse> batchRejectSchedules(List<Long> scheduleIds, String reason) {
        RejectScheduleRequest req = new RejectScheduleRequest();
        req.setReason(reason);
        List<DoctorScheduleResponse> results = new ArrayList<>();
        for (Long id : scheduleIds) {
            results.add(rejectSchedule(id, req));
        }
        return results;
    }

    @Override
    @Transactional
    public List<DoctorScheduleResponse> batchApproveLeave(List<Long> scheduleIds) {
        List<DoctorScheduleResponse> results = new ArrayList<>();
        for (Long id : scheduleIds) {
            results.add(approveLeave(id));
        }
        return results;
    }

    @Override
    @Transactional
    public List<DoctorScheduleResponse> batchRejectLeave(List<Long> scheduleIds, String reason) {
        RejectScheduleRequest req = new RejectScheduleRequest();
        req.setReason(reason);
        List<DoctorScheduleResponse> results = new ArrayList<>();
        for (Long id : scheduleIds) {
            results.add(rejectLeave(id, req));
        }
        return results;
    }

    private int countActiveBookedAppointments(Long scheduleId) {
        if (timeSlotRepository == null || scheduleId == null) {
            return 0;
        }
        return (int) timeSlotRepository.findByDoctorScheduleId(scheduleId).stream()
                .filter(ts -> Boolean.TRUE.equals(ts.getBooked()))
                .filter(ts -> {
                    Appointment apt = ts.getAppointment();
                    return apt == null || apt.getStatus() != AppointmentStatus.CANCELLED;
                })
                .count();
    }

    private DoctorResponse mapToDoctorResponse(Doctor doctor) {
        return DoctorResponse.builder()
                .id(doctor.getId())
                .fullName(doctor.getUser().getFullName())
                .specialty(doctor.getSpecialty() != null ? SpecialtyResponse.builder()
                        .id(doctor.getSpecialty().getId())
                        .name(doctor.getSpecialty().getName())
                        .build() : null)
                .consultationFee(doctor.getConsultationFee())
                .phone(doctor.getUser().getPhone())
                .email(doctor.getUser().getEmail())
                .biography(doctor.getBiography())
                .active(doctor.getActive())
                .createdAt(doctor.getCreatedAt())
                .build();
    }

    private DoctorScheduleResponse mapToScheduleResponse(DoctorSchedule schedule) {
        return DoctorScheduleResponse.builder()
                .id(schedule.getId())
                .doctorId(schedule.getDoctor().getId())
                .doctorName(schedule.getDoctor().getUser().getFullName())
                .workingDate(schedule.getWorkingDate())
                .startTime(schedule.getStartTime())
                .endTime(schedule.getEndTime())
                .active(schedule.getActive())
                .status(schedule.getStatus())
                .rejectionReason(schedule.getRejectionReason())
                .leaveReason(schedule.getLeaveReason())
                .batchId(schedule.getBatchId())
                .leaveBatchId(schedule.getLeaveBatchId())
                .bookedAppointmentsCount(countActiveBookedAppointments(schedule.getId()))
                .build();
    }
}
