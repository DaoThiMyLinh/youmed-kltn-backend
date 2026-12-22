package com.youmed.service.impl;

import com.youmed.dto.request.DoctorScheduleRequest;
import com.youmed.dto.request.DoctorScheduleRangeRequest;
import com.youmed.dto.request.LeaveScheduleRequest;
import com.youmed.dto.request.LeaveScheduleRangeRequest;
import com.youmed.dto.response.DoctorScheduleResponse;
import com.youmed.dto.response.DoctorScheduleRangeResponse;
import com.youmed.dto.response.LeaveScheduleRangeResponse;
import com.youmed.dto.response.TimeSlotResponse;
import com.youmed.entity.Appointment;
import com.youmed.entity.Doctor;
import com.youmed.entity.DoctorSchedule;
import com.youmed.entity.TimeSlot;
import com.youmed.enums.AppointmentStatus;
import com.youmed.exception.BadRequestException;
import com.youmed.exception.DuplicateResourceException;
import com.youmed.exception.ResourceNotFoundException;
import com.youmed.repository.DoctorRepository;
import com.youmed.repository.DoctorScheduleRepository;
import com.youmed.repository.TimeSlotRepository;
import com.youmed.repository.UserRepository;
import com.youmed.service.DoctorScheduleService;
import com.youmed.service.TimeSlotService;
import com.youmed.entity.User;
import com.youmed.enums.ScheduleStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DoctorScheduleServiceImpl implements DoctorScheduleService {

    private final DoctorScheduleRepository doctorScheduleRepository;
    private final DoctorRepository doctorRepository;
    private final UserRepository userRepository;
    private final TimeSlotService timeSlotService;

    private void validateOwnership(Long requestDoctorId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("User not authenticated");
        }

        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (isAdmin) {
            return;
        }

        String currentEmail = auth.getName();
        User user = userRepository.findByEmail(currentEmail)
                .orElseThrow(() -> new AccessDeniedException("User not found"));

        Doctor doctor = doctorRepository.findByUserId(user.getId())
                .orElseThrow(() -> new AccessDeniedException("Doctor profile not found"));

        if (!doctor.getId().equals(requestDoctorId)) {
            throw new AccessDeniedException("You can only create schedules for yourself");
        }
    }
    private final TimeSlotRepository timeSlotRepository;

    @Override
    @Transactional
    public DoctorScheduleResponse createSchedule(DoctorScheduleRequest request) {
        validateOwnership(request.getDoctorId());
        
        LocalTime minStartTime = LocalTime.of(6, 30);
        LocalTime maxEndTime = LocalTime.of(16, 30);

        if (request.getStartTime().isBefore(minStartTime)) {
            throw new IllegalArgumentException("Start time cannot be before 06:30");
        }
        if (request.getEndTime().isAfter(maxEndTime)) {
            throw new IllegalArgumentException("End time cannot be after 16:30");
        }
        if (request.getStartTime().getMinute() != 0 && request.getStartTime().getMinute() != 30) {
            throw new IllegalArgumentException("Start time minute must be 00 or 30");
        }
        if (request.getEndTime().getMinute() != 0 && request.getEndTime().getMinute() != 30) {
            throw new IllegalArgumentException("End time minute must be 00 or 30");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        Doctor doctor = doctorRepository.findById(request.getDoctorId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found"));

        if (doctorScheduleRepository.findByDoctorIdAndWorkingDate(request.getDoctorId(), request.getWorkingDate()).isPresent()) {
            throw new DuplicateResourceException("Schedule already exists for this doctor on the given date");
        }

        DoctorSchedule schedule = DoctorSchedule.builder()
                .doctor(doctor)
                .workingDate(request.getWorkingDate())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .active(true)
                .status(ScheduleStatus.PENDING)
                .build();

        schedule = doctorScheduleRepository.save(schedule);
        timeSlotService.generateTimeSlots(schedule);

        return mapToResponse(schedule);
    }

    @Override
    @Transactional
    public DoctorScheduleRangeResponse createScheduleRange(DoctorScheduleRangeRequest request) {
        validateOwnership(request.getDoctorId());
        
        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new IllegalArgumentException("Start date must be before or equal to end date");
        }
        if (request.getStartDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Cannot create schedule for past dates");
        }

        LocalTime minStartTime = LocalTime.of(6, 30);
        LocalTime maxEndTime = LocalTime.of(16, 30);

        if (request.getStartTime().isBefore(minStartTime)) {
            throw new IllegalArgumentException("Start time cannot be before 06:30");
        }
        if (request.getEndTime().isAfter(maxEndTime)) {
            throw new IllegalArgumentException("End time cannot be after 16:30");
        }
        if (request.getStartTime().getMinute() != 0 && request.getStartTime().getMinute() != 30) {
            throw new IllegalArgumentException("Start time minute must be 00 or 30");
        }
        if (request.getEndTime().getMinute() != 0 && request.getEndTime().getMinute() != 30) {
            throw new IllegalArgumentException("End time minute must be 00 or 30");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }

        Doctor doctor = doctorRepository.findById(request.getDoctorId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found"));

        List<LocalDate> createdDates = new ArrayList<>();
        List<LocalDate> skippedDates = new ArrayList<>();
        String batchId = UUID.randomUUID().toString();

        LocalDate currentDate = request.getStartDate();
        while (!currentDate.isAfter(request.getEndDate())) {
            if (doctorScheduleRepository.findByDoctorIdAndWorkingDate(request.getDoctorId(), currentDate).isPresent()) {
                skippedDates.add(currentDate);
            } else {
                DoctorSchedule schedule = DoctorSchedule.builder()
                        .doctor(doctor)
                        .workingDate(currentDate)
                        .startTime(request.getStartTime())
                        .endTime(request.getEndTime())
                        .active(true)
                        .status(ScheduleStatus.PENDING)
                        .batchId(batchId)
                        .build();
                schedule = doctorScheduleRepository.save(schedule);
                timeSlotService.generateTimeSlots(schedule);
                createdDates.add(currentDate);
            }
            currentDate = currentDate.plusDays(1);
        }

        String message = createdDates.isEmpty() 
            ? "Không có ngày mới nào được tạo" 
            : "Tạo lịch làm việc hoàn tất";

        return DoctorScheduleRangeResponse.builder()
                .message(message)
                .createdDates(createdDates)
                .skippedDates(skippedDates)
                .build();
    }

    @Override
    public List<DoctorScheduleResponse> getSchedulesByDoctor(Long doctorId) {
        return doctorScheduleRepository.findByDoctorId(doctorId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void deleteSchedule(Long id) {
        DoctorSchedule schedule = doctorScheduleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));
        
        validateOwnership(schedule.getDoctor().getId());

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        if (!isAdmin && (schedule.getStatus() == ScheduleStatus.APPROVED || schedule.getStatus() == ScheduleStatus.LEAVE_REQUESTED)) {
            throw new BadRequestException("Lịch làm việc đã được duyệt không thể tự xóa. Vui lòng gửi yêu cầu xin nghỉ đột xuất để Trưởng khoa phê duyệt.");
        }

        timeSlotService.deleteSlotsBySchedule(id);
        doctorScheduleRepository.delete(schedule);
    }

    @Override
    @Transactional
    public DoctorScheduleResponse requestLeave(Long scheduleId, LeaveScheduleRequest request) {
        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        validateOwnership(schedule.getDoctor().getId());

        if (schedule.getStatus() != ScheduleStatus.APPROVED) {
            throw new BadRequestException("Chỉ có thể gửi yêu cầu xin nghỉ đột xuất cho lịch làm việc đã được phê duyệt.");
        }
        if (schedule.getWorkingDate().isBefore(LocalDate.now())) {
            throw new BadRequestException("Không thể xin nghỉ cho ngày làm việc trong quá khứ.");
        }
        if (hasInProgressOrCompletedAppointments(schedule.getId())) {
            throw new BadRequestException("Không thể xin nghỉ vì ngày làm việc này đã có bệnh nhân được tiếp nhận hoặc đang/đã khám.");
        }

        schedule.setStatus(ScheduleStatus.LEAVE_REQUESTED);
        schedule.setLeaveReason(request.getReason().trim());
        schedule.setLeaveBatchId(UUID.randomUUID().toString());
        schedule.setRejectionReason(null);
        schedule = doctorScheduleRepository.save(schedule);

        return mapToResponse(schedule);
    }

    @Override
    @Transactional
    public LeaveScheduleRangeResponse requestLeaveRange(LeaveScheduleRangeRequest request) {
        validateOwnership(request.getDoctorId());

        Set<LocalDate> targetDates = new LinkedHashSet<>();
        if (request.getDates() != null && !request.getDates().isEmpty()) {
            request.getDates().stream()
                    .filter(d -> d != null)
                    .sorted()
                    .forEach(targetDates::add);
        } else {
            if (request.getStartDate() == null || request.getEndDate() == null) {
                throw new IllegalArgumentException("Vui lòng chọn danh sách ngày hoặc khoảng ngày xin nghỉ.");
            }
            if (request.getStartDate().isAfter(request.getEndDate())) {
                throw new IllegalArgumentException("Ngày bắt đầu phải nhỏ hơn hoặc bằng ngày kết thúc.");
            }
            LocalDate d = request.getStartDate();
            while (!d.isAfter(request.getEndDate())) {
                targetDates.add(d);
                d = d.plusDays(1);
            }
        }

        if (targetDates.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 ngày để xin nghỉ.");
        }

        LocalDate minDate = targetDates.stream().min(LocalDate::compareTo).orElseThrow();
        LocalDate maxDate = targetDates.stream().max(LocalDate::compareTo).orElseThrow();
        LocalDate today = LocalDate.now();

        if (maxDate.isBefore(today)) {
            throw new BadRequestException("Không thể gửi yêu cầu xin nghỉ cho các ngày trong quá khứ.");
        }

        doctorRepository.findById(request.getDoctorId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found"));

        List<DoctorSchedule> existingSchedules = doctorScheduleRepository
                .findByDoctorIdAndWorkingDateBetweenOrderByWorkingDateAsc(
                        request.getDoctorId(),
                        minDate,
                        maxDate
                );

        Map<LocalDate, DoctorSchedule> scheduleByDate = existingSchedules.stream()
                .collect(Collectors.toMap(DoctorSchedule::getWorkingDate, Function.identity(), (a, b) -> a));

        List<LocalDate> requestedDates = new ArrayList<>();
        List<LocalDate> skippedDates = new ArrayList<>();
        int affectedAppointmentsCount = 0;
        String leaveBatchId = UUID.randomUUID().toString();

        for (LocalDate currentDate : targetDates) {
            DoctorSchedule schedule = scheduleByDate.get(currentDate);
            if (schedule == null
                    || currentDate.isBefore(today)
                    || schedule.getStatus() != ScheduleStatus.APPROVED
                    || hasInProgressOrCompletedAppointments(schedule.getId())) {
                skippedDates.add(currentDate);
            } else {
                schedule.setStatus(ScheduleStatus.LEAVE_REQUESTED);
                schedule.setLeaveReason(request.getReason().trim());
                schedule.setLeaveBatchId(leaveBatchId);
                schedule.setRejectionReason(null);
                doctorScheduleRepository.save(schedule);

                requestedDates.add(currentDate);
                affectedAppointmentsCount += countActiveBookedAppointments(schedule.getId());
            }
        }

        String message = requestedDates.isEmpty()
                ? "Không có ngày lịch đã duyệt hợp lệ nào trong các ngày đã chọn để xin nghỉ."
                : "Đã gửi yêu cầu xin nghỉ đột xuất cho " + requestedDates.size() + " ngày, đang chờ Trưởng khoa phê duyệt.";

        return LeaveScheduleRangeResponse.builder()
                .message(message)
                .requestedDates(requestedDates)
                .skippedDates(skippedDates)
                .affectedAppointmentsCount(affectedAppointmentsCount)
                .build();
    }

    @Override
    @Transactional
    public DoctorScheduleResponse cancelLeaveRequest(Long scheduleId) {
        DoctorSchedule schedule = doctorScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found"));

        validateOwnership(schedule.getDoctor().getId());

        if (schedule.getStatus() != ScheduleStatus.LEAVE_REQUESTED) {
            throw new BadRequestException("Lịch làm việc này không ở trạng thái chờ duyệt nghỉ.");
        }

        schedule.setStatus(ScheduleStatus.APPROVED);
        schedule.setLeaveReason(null);
        schedule.setLeaveBatchId(null);
        schedule = doctorScheduleRepository.save(schedule);

        return mapToResponse(schedule);
    }

    private boolean hasInProgressOrCompletedAppointments(Long scheduleId) {
        if (timeSlotRepository == null || scheduleId == null) {
            return false;
        }
        List<TimeSlot> slots = timeSlotRepository.findByDoctorScheduleId(scheduleId);
        return slots.stream()
                .map(TimeSlot::getAppointment)
                .filter(apt -> apt != null && apt.getStatus() != null)
                .anyMatch(apt -> apt.getStatus() == AppointmentStatus.CHECKED_IN
                        || apt.getStatus() == AppointmentStatus.IN_PROGRESS
                        || apt.getStatus() == AppointmentStatus.COMPLETED);
    }

    private int countActiveBookedAppointments(Long scheduleId) {
        if (timeSlotRepository == null || scheduleId == null) {
            return 0;
        }
        List<TimeSlot> slots = timeSlotRepository.findByDoctorScheduleId(scheduleId);
        return (int) slots.stream()
                .filter(ts -> Boolean.TRUE.equals(ts.getBooked()))
                .filter(ts -> {
                    Appointment apt = ts.getAppointment();
                    return apt == null || apt.getStatus() != AppointmentStatus.CANCELLED;
                })
                .count();
    }

    @Override
    public List<TimeSlotResponse> getSlotsByDoctorAndDate(Long doctorId, LocalDate date) {
        return timeSlotRepository.findAvailableSlots(doctorId, date).stream()
                .map(this::mapToSlotResponse)
                .collect(Collectors.toList());
    }

    private DoctorScheduleResponse mapToResponse(DoctorSchedule schedule) {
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

    private TimeSlotResponse mapToSlotResponse(TimeSlot slot) {
        LocalDateTime now = LocalDateTime.now();
        boolean isPast = slot.getStartDateTime().isBefore(now);
        boolean isBookable = !Boolean.TRUE.equals(slot.getBooked())
                && !slot.getStartDateTime().isBefore(now.plusMinutes(30));

        return TimeSlotResponse.builder()
                .id(slot.getId())
                .doctorScheduleId(slot.getDoctorSchedule().getId())
                .startDateTime(slot.getStartDateTime())
                .endDateTime(slot.getEndDateTime())
                .booked(slot.getBooked())
                .appointmentId(slot.getAppointment() != null ? slot.getAppointment().getId() : null)
                .isPast(isPast)
                .isBookable(isBookable)
                .build();
    }
}
