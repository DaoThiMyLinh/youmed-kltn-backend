package com.youmed.service.impl;

import com.youmed.dto.request.CreateAppointmentRequest;
import com.youmed.dto.response.AppointmentResponse;
import com.youmed.entity.Appointment;
import com.youmed.entity.Doctor;
import com.youmed.entity.User;
import com.youmed.entity.TimeSlot;
import com.youmed.enums.AppointmentStatus;
import com.youmed.exception.BadRequestException;
import com.youmed.exception.DuplicateResourceException;
import com.youmed.exception.ResourceNotFoundException;
import com.youmed.repository.AppointmentRepository;
import com.youmed.repository.DoctorRepository;
import com.youmed.repository.TimeSlotRepository;
import com.youmed.repository.UserRepository;
import com.youmed.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
@RequiredArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {

    private final AppointmentRepository appointmentRepository;

    private final UserRepository userRepository;

    private final DoctorRepository doctorRepository;

    private final TimeSlotRepository timeSlotRepository;

    private final com.youmed.service.InvoiceService invoiceService;
    
    private final com.youmed.repository.InvoiceRepository invoiceRepository;
    private final com.youmed.repository.DoctorReviewRepository doctorReviewRepository;

    private final JdbcTemplate jdbcTemplate;

    @Value("${app.checkin.time-constraint-enabled:false}")
    private boolean checkInTimeConstraintEnabled;

    @Value("${app.checkin.early-minutes:30}")
    private int checkInEarlyMinutes;

    @PostConstruct
    public void cleanupOldCancelledAppointments() {
        try {
            jdbcTemplate.execute("UPDATE appointments SET time_slot_id = NULL WHERE status = 'CANCELLED' AND time_slot_id IS NOT NULL");
            System.out.println("Cleaned up time_slot_id for CANCELLED appointments.");
        } catch (Exception e) {
            System.err.println("Failed to clean up cancelled appointments: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public AppointmentResponse createAppointment(CreateAppointmentRequest request) {

        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        User patient = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        TimeSlot timeSlot = timeSlotRepository.findById(request.getTimeSlotId())
                .orElseThrow(() -> new ResourceNotFoundException("Time slot not found"));

        if (Boolean.TRUE.equals(timeSlot.getBooked())) {
            throw new DuplicateResourceException("Khung giờ này đã có người đặt, vui lòng chọn giờ khác");
        }

        if (timeSlot.getStartDateTime().isBefore(LocalDateTime.now().plusMinutes(30))) {
            throw new BadRequestException("Lịch hẹn cần được đặt trước giờ khám ít nhất 30 phút");
        }

        Doctor doctor = timeSlot.getDoctorSchedule().getDoctor();

        if (!Boolean.TRUE.equals(timeSlot.getActive())) {
            throw new BadRequestException("Khung giờ khám không khả dụng");
        }

        if (!Boolean.TRUE.equals(timeSlot.getDoctorSchedule().getActive())) {
            throw new BadRequestException("Lịch làm việc của bác sĩ chưa kích hoạt");
        }

        if (timeSlot.getDoctorSchedule().getStatus() != com.youmed.enums.ScheduleStatus.APPROVED) {
            throw new BadRequestException("Lịch làm việc của bác sĩ chưa được duyệt");
        }

        if (!Boolean.TRUE.equals(doctor.getActive())) {
            throw new BadRequestException("Bác sĩ hiện không hoạt động");
        }

        if (appointmentRepository.existsByPatientIdAndTimeSlotStartDateTimeAndStatusNot(
                patient.getId(),
                timeSlot.getStartDateTime(),
                AppointmentStatus.CANCELLED)) {
            throw new BadRequestException("Bạn đã có một lịch hẹn khác vào khung giờ này");
        }

        Appointment appointment = Appointment.builder()
                .patient(patient)
                .doctor(doctor)
                .timeSlot(timeSlot)
                .appointmentTime(timeSlot.getStartDateTime())
                .reason(request.getReason())
                .status(AppointmentStatus.PENDING)
                .build();

        appointment = appointmentRepository.save(appointment);

        timeSlot.setBooked(true);
        timeSlot.setAppointment(appointment);
        timeSlotRepository.save(timeSlot);

        return mapToResponse(appointment);
    }

    @Override
    public Page<AppointmentResponse> getMyAppointments(String status, int page, int size, String sortBy, String sortDir) {

        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        User patient = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (status == null || status.trim().isEmpty()) {
            return appointmentRepository
                    .findByPatientId(patient.getId(), pageable)
                    .map(this::mapToResponse);
        }

        try {
            AppointmentStatus appointmentStatus = AppointmentStatus.valueOf(status.trim().toUpperCase());
            return appointmentRepository
                    .findByPatientIdAndStatus(patient.getId(), appointmentStatus, pageable)
                    .map(this::mapToResponse);
        } catch (IllegalArgumentException e) {
            return Page.empty(pageable);
        }
    }

    @Override
    public Page<AppointmentResponse> getDoctorAppointments(
            String status,
            int page,
            int size,
            String sortBy,
            String sortDir
    ) {

        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Doctor doctor = doctorRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found for this user"));

        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        if (status == null || status.trim().isEmpty()) {
            return appointmentRepository
                    .findByDoctorId(doctor.getId(), pageable)
                    .map(this::mapToResponse);
        }

        try {
            AppointmentStatus appointmentStatus = AppointmentStatus.valueOf(status.trim().toUpperCase());
            return appointmentRepository
                    .findByDoctorIdAndStatus(doctor.getId(), appointmentStatus, pageable)
                    .map(this::mapToResponse);
        } catch (IllegalArgumentException e) {
            return Page.empty(pageable);
        }
    }

    @Override
    @Transactional
    public AppointmentResponse updateStatus(
            Long appointmentId,
            String status
    ) {

        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Doctor doctor = doctorRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Doctor not found for this user"));

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Appointment not found"));

        if (!appointment.getDoctor().getId().equals(doctor.getId())) {
            throw new BadRequestException("You are not allowed to update this appointment");
        }

        AppointmentStatus oldStatus = appointment.getStatus();
        AppointmentStatus newStatus = AppointmentStatus.valueOf(status);
        appointment.setStatus(newStatus);

        appointmentRepository.save(appointment);
        
        if (newStatus == AppointmentStatus.CANCELLED) {
            if (oldStatus != AppointmentStatus.COMPLETED 
                && oldStatus != AppointmentStatus.CHECKED_IN 
                && oldStatus != AppointmentStatus.IN_PROGRESS) {
                TimeSlot timeSlot = appointment.getTimeSlot();
                if (timeSlot != null) {
                    timeSlot.setBooked(false);
                    timeSlot.setAppointment(null);
                    timeSlotRepository.save(timeSlot);
                }
                appointment.setTimeSlot(null);
                appointmentRepository.save(appointment);
            }
        }

        return mapToResponse(appointment);
    }

    @Override
    @Transactional
    public AppointmentResponse cancelAppointment(Long appointmentId) {
        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        User patient = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));

        if (!appointment.getPatient().getId().equals(patient.getId())) {
            throw new BadRequestException("You are not allowed to cancel this appointment");
        }

        if (appointment.getStatus() != AppointmentStatus.PENDING) {
            throw new BadRequestException("You can only cancel PENDING appointments");
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointmentRepository.save(appointment);

        TimeSlot timeSlot = appointment.getTimeSlot();
        if (timeSlot != null) {
            timeSlot.setBooked(false);
            timeSlot.setAppointment(null);
            timeSlotRepository.save(timeSlot);
            
            appointment.setTimeSlot(null);
            appointmentRepository.save(appointment);
        }

        return mapToResponse(appointment);
    }

    @Override
    public Page<AppointmentResponse> getAllAppointments(String status, int page, int size, String sortBy, String sortDir) {
        return getAllAppointments("", status, null, page, size, sortBy, sortDir);
    }

    @Override
    public Page<AppointmentResponse> getAllAppointments(String keyword, String status, String date, int page, int size, String sortBy, String sortDir) {
        String safeKeyword = (keyword == null) ? "" : keyword.trim().replace("#", "");
        String safeStatus = (status == null || "ALL".equalsIgnoreCase(status.trim())) ? "" : status.trim();

        LocalDateTime startDate = null;
        LocalDateTime endDate = null;
        if (date != null && !date.trim().isEmpty()) {
            try {
                java.time.LocalDate localDate = java.time.LocalDate.parse(date.trim());
                startDate = localDate.atStartOfDay();
                endDate = localDate.atTime(java.time.LocalTime.MAX);
            } catch (Exception ignored) {
            }
        }

        Sort sort = sortDir.equalsIgnoreCase(Sort.Direction.ASC.name()) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);

        return appointmentRepository.searchAppointments(safeKeyword, safeStatus, startDate, endDate, pageable)
                .map(this::mapToResponse);
    }

    @Override
    @Transactional
    public AppointmentResponse createAppointmentForPatient(CreateAppointmentRequest request, Long patientId) {
        User patient = userRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found"));

        TimeSlot timeSlot = timeSlotRepository.findById(request.getTimeSlotId())
                .orElseThrow(() -> new ResourceNotFoundException("Time slot not found"));

        if (Boolean.TRUE.equals(timeSlot.getBooked())) {
            throw new DuplicateResourceException("Khung giờ này đã có người đặt, vui lòng chọn giờ khác");
        }

        if (timeSlot.getStartDateTime().isBefore(LocalDateTime.now().plusMinutes(30))) {
            throw new BadRequestException("Lịch hẹn cần được đặt trước giờ khám ít nhất 30 phút");
        }

        Doctor doctor = timeSlot.getDoctorSchedule().getDoctor();

        if (!Boolean.TRUE.equals(timeSlot.getActive())) {
            throw new BadRequestException("Khung giờ khám không khả dụng");
        }

        if (!Boolean.TRUE.equals(timeSlot.getDoctorSchedule().getActive())) {
            throw new BadRequestException("Lịch làm việc của bác sĩ chưa kích hoạt");
        }

        if (timeSlot.getDoctorSchedule().getStatus() != com.youmed.enums.ScheduleStatus.APPROVED) {
            throw new BadRequestException("Lịch làm việc của bác sĩ chưa được duyệt");
        }

        if (!Boolean.TRUE.equals(doctor.getActive())) {
            throw new BadRequestException("Bác sĩ hiện không hoạt động");
        }

        if (appointmentRepository.existsByPatientIdAndTimeSlotStartDateTimeAndStatusNot(
                patient.getId(),
                timeSlot.getStartDateTime(),
                AppointmentStatus.CANCELLED)) {
            throw new BadRequestException("Bệnh nhân đã có một lịch hẹn khác vào khung giờ này");
        }

        Appointment appointment = Appointment.builder()
                .patient(patient)
                .doctor(doctor)
                .timeSlot(timeSlot)
                .appointmentTime(timeSlot.getStartDateTime())
                .reason(request.getReason())
                .status(AppointmentStatus.CONFIRMED)
                .build();

        appointment = appointmentRepository.save(appointment);

        timeSlot.setBooked(true);
        timeSlot.setAppointment(appointment);
        timeSlotRepository.save(timeSlot);

        return mapToResponse(appointment);
    }

    @Override
    @Transactional
    public AppointmentResponse checkInPatient(Long appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));

        if (appointment.getStatus() != AppointmentStatus.PENDING && appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BadRequestException("Can only check in PENDING or CONFIRMED appointments");
        }

        if (checkInTimeConstraintEnabled && appointment.getAppointmentTime() != null) {
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime aptTime = appointment.getAppointmentTime();
            LocalDateTime earliestCheckIn = aptTime.minusMinutes(checkInEarlyMinutes);

            if (now.isBefore(earliestCheckIn)) {
                String openTimeStr = earliestCheckIn.format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"));
                throw new BadRequestException(
                        "Chưa đến giờ check-in. Chỉ có thể check-in trước giờ khám tối đa "
                                + checkInEarlyMinutes + " phút (từ " + openTimeStr + ")."
                );
            }
            if (now.isAfter(aptTime)) {
                throw new BadRequestException("Đã quá giờ hẹn khám, không thể check-in.");
            }
        }

        appointment.setStatus(AppointmentStatus.CHECKED_IN);
        appointmentRepository.save(appointment);

        // Auto-generate consultation fee invoice if not exists
        if (invoiceRepository.findByAppointmentId(appointmentId).isEmpty()) {
            Double fee = appointment.getDoctor().getConsultationFee();
            if (fee == null) {
                fee = 150000.0; // Default consultation fee
            }
            invoiceService.createInvoice(
                    appointment.getPatient().getId(),
                    appointment.getId(),
                    java.math.BigDecimal.valueOf(fee),
                    com.youmed.enums.InvoiceType.CONSULTATION,
                    "Phí khám bệnh ban đầu"
            );
        }

        return mapToResponse(appointment);
    }
    @Override
    public AppointmentResponse confirmAppointment(Long appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));

        if (appointment.getStatus() != AppointmentStatus.PENDING) {
            throw new BadRequestException("Can only confirm PENDING appointments");
        }

        appointment.setStatus(AppointmentStatus.CONFIRMED);
        appointment = appointmentRepository.save(appointment);

        return mapToResponse(appointment);
    }

    private AppointmentResponse mapToResponse(Appointment appointment) {

        boolean hasReviewed = false;
        Integer reviewRating = null;
        Long reviewId = null;

        if (doctorReviewRepository != null && appointment.getStatus() == AppointmentStatus.COMPLETED) {
            java.util.Optional<com.youmed.entity.DoctorReview> reviewOpt = doctorReviewRepository.findByAppointmentId(appointment.getId());
            if (reviewOpt.isPresent()) {
                hasReviewed = true;
                reviewRating = reviewOpt.get().getRating();
                reviewId = reviewOpt.get().getId();
            }
        }

        return AppointmentResponse.builder()
                .id(appointment.getId())
                .patientId(appointment.getPatient().getId())
                .patientName(appointment.getPatient().getFullName())
                .patientPhone(appointment.getPatient().getPhone())
                .patientGender(appointment.getPatient().getGender())
                .doctorId(appointment.getDoctor().getId())
                .doctorName(appointment.getDoctor().getUser().getFullName())
                .specialization(appointment.getDoctor().getSpecialty() != null ? appointment.getDoctor().getSpecialty().getName() : null)
                .appointmentTime(appointment.getAppointmentTime())
                .reason(appointment.getReason())
                .status(appointment.getStatus())
                .createdAt(appointment.getCreatedAt())
                .hasReviewed(hasReviewed)
                .reviewRating(reviewRating)
                .reviewId(reviewId)
                .build();
    }
}