package com.youmed.service.impl;

import com.youmed.dto.CreatePrescriptionItemRequest;
import com.youmed.dto.CreatePrescriptionRequest;
import com.youmed.dto.PrescriptionResponse;
import com.youmed.dto.ai.AiChatRequest;
import com.youmed.dto.ai.AiChatResponse;
import com.youmed.dto.request.CreateAppointmentRequest;
import com.youmed.dto.request.DoctorScheduleRequest;
import com.youmed.dto.request.MedicalRecordCreateRequest;
import com.youmed.dto.request.RegisterRequest;
import com.youmed.dto.request.RejectScheduleRequest;
import com.youmed.dto.request.VerifyOtpRequest;
import com.youmed.dto.response.AppointmentResponse;
import com.youmed.dto.response.DoctorResponse;
import com.youmed.dto.response.DoctorScheduleResponse;
import com.youmed.dto.response.LoginResponse;
import com.youmed.dto.response.MedicalRecordResponse;
import com.youmed.dto.response.RegisterResponse;
import com.youmed.entity.Appointment;
import com.youmed.entity.Doctor;
import com.youmed.entity.DoctorSchedule;
import com.youmed.entity.MedicalRecord;
import com.youmed.entity.OtpEntity;
import com.youmed.entity.Prescription;
import com.youmed.entity.Specialty;
import com.youmed.entity.TimeSlot;
import com.youmed.entity.User;
import com.youmed.enums.AppointmentStatus;
import com.youmed.enums.InvoiceType;
import com.youmed.enums.Role;
import com.youmed.enums.ScheduleStatus;
import com.youmed.exception.BadRequestException;
import com.youmed.exception.DuplicateResourceException;
import com.youmed.exception.ResourceNotFoundException;
import com.youmed.repository.AppointmentRepository;
import com.youmed.repository.DoctorRepository;
import com.youmed.repository.DoctorReviewRepository;
import com.youmed.repository.DoctorScheduleRepository;
import com.youmed.repository.InvoiceRepository;
import com.youmed.repository.MedicalRecordRepository;
import com.youmed.repository.OtpRepository;
import com.youmed.repository.PrescriptionRepository;
import com.youmed.repository.SpecialtyRepository;
import com.youmed.repository.SymptomRepository;
import com.youmed.repository.TimeSlotRepository;
import com.youmed.repository.UserRepository;
import com.youmed.service.EmailService;
import com.youmed.service.GeminiAiService;
import com.youmed.service.InvoiceService;
import com.youmed.service.JwtService;
import com.youmed.service.TimeSlotService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Bộ kiểm thử tự động 21 TestCases (7 N / 7 A / 7 B) cho 7 phân hệ cốt lõi hệ thống YouMed:
 * UC01, UC02, UC03, UC04, UC07, UC08 và Chatbot AI.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("YouMed System Test Suite — 21 TestCases (7 N / 7 A / 7 B)")
class YouMedSystemTestCasesTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void mockAuth(String email) {
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        lenient().when(securityContext.getAuthentication()).thenReturn(authentication);
        lenient().when(authentication.getName()).thenReturn(email);
        lenient().when(authentication.isAuthenticated()).thenReturn(true);
        lenient().when(authentication.getAuthorities()).thenReturn(Collections.emptyList());
        SecurityContextHolder.setContext(securityContext);
    }

    // =========================================================================
    // 1. UC01: ĐĂNG KÝ TÀI KHOẢN & OTP EMAIL (Đào Thị Mỹ Linh)
    // =========================================================================
    @Nested
    @DisplayName("UC01 - Đăng ký tài khoản & OTP Email (1 N / 1 A / 1 B)")
    class UC01_RegistrationAndOtpTests {

        @Mock private UserRepository userRepository;
        @Mock private PasswordEncoder passwordEncoder;
        @Mock private AuthenticationManager authenticationManager;
        @Mock private JwtService jwtService;
        @Mock private OtpRepository otpRepository;
        @Mock private EmailService emailService;

        @InjectMocks private AuthServiceImpl authService;

        @Test
        @DisplayName("UC01-N [Normal]: Đăng ký và xác thực OTP hợp lệ thành công")
        void uc01_Normal_registerAndVerifyOtpSuccess() {
            RegisterRequest regReq = new RegisterRequest();
            regReq.setFullName("Nguyễn Văn An");
            regReq.setEmail("an.nguyen@youmed.vn");
            regReq.setPassword("Password@123");

            when(userRepository.existsByEmail(regReq.getEmail())).thenReturn(false);
            when(otpRepository.findByEmail(regReq.getEmail())).thenReturn(Optional.empty());
            when(passwordEncoder.encode("Password@123")).thenReturn("$2a$10$encoded");

            RegisterResponse regRes = authService.register(regReq);
            assertEquals("an.nguyen@youmed.vn", regRes.getEmail());
            assertEquals(Role.PATIENT.name(), regRes.getRole());
            verify(emailService, times(1)).sendOtpEmail(eq("an.nguyen@youmed.vn"), anyString());

            OtpEntity validOtp = new OtpEntity();
            validOtp.setEmail("an.nguyen@youmed.vn");
            validOtp.setFullName("Nguyễn Văn An");
            validOtp.setPassword("$2a$10$encoded");
            validOtp.setOtp("123456");
            validOtp.setExpiryDate(LocalDateTime.now().plusMinutes(5));

            VerifyOtpRequest verifyReq = new VerifyOtpRequest();
            verifyReq.setEmail("an.nguyen@youmed.vn");
            verifyReq.setOtp("123456");

            User savedUser = User.builder()
                    .id(10L).fullName("Nguyễn Văn An").email("an.nguyen@youmed.vn")
                    .role(Role.PATIENT).enabled(true).build();

            when(otpRepository.findByEmail("an.nguyen@youmed.vn")).thenReturn(Optional.of(validOtp));
            when(userRepository.save(any(User.class))).thenReturn(savedUser);
            when(jwtService.generateToken(savedUser)).thenReturn("mock-jwt-token");

            LoginResponse loginRes = authService.verifyOtp(verifyReq);
            assertNotNull(loginRes.getToken());
            assertEquals("PATIENT", loginRes.getRole());
            verify(otpRepository, times(1)).delete(validOtp);
        }

        @Test
        @DisplayName("UC01-A [Abnormal]: Email đã tồn tại bị từ chối đăng ký")
        void uc01_Abnormal_duplicateEmailRejected() {
            RegisterRequest regReq = new RegisterRequest();
            regReq.setFullName("Trần Thị B");
            regReq.setEmail("existing@youmed.vn");
            regReq.setPassword("Password@123");

            when(userRepository.existsByEmail("existing@youmed.vn")).thenReturn(true);

            DuplicateResourceException ex = assertThrows(
                    DuplicateResourceException.class,
                    () -> authService.register(regReq)
            );
            assertEquals("Email already exists", ex.getMessage());
            verify(otpRepository, never()).save(any());
            verify(emailService, never()).sendOtpEmail(anyString(), anyString());
        }

        @Test
        @DisplayName("UC01-B [Boundary]: Mã OTP đã hết hạn (> 5 phút) bị từ chối")
        void uc01_Boundary_expiredOtpRejected() {
            OtpEntity expiredOtp = new OtpEntity();
            expiredOtp.setEmail("an.nguyen@youmed.vn");
            expiredOtp.setOtp("123456");
            expiredOtp.setExpiryDate(LocalDateTime.now().minusSeconds(1));

            VerifyOtpRequest verifyReq = new VerifyOtpRequest();
            verifyReq.setEmail("an.nguyen@youmed.vn");
            verifyReq.setOtp("123456");

            when(otpRepository.findByEmail("an.nguyen@youmed.vn")).thenReturn(Optional.of(expiredOtp));

            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> authService.verifyOtp(verifyReq)
            );
            assertEquals("OTP has expired", ex.getMessage());
            verify(userRepository, never()).save(any());
        }
    }

    // =========================================================================
    // 2. UC02: TRA CỨU CHUYÊN KHOA & BÁC SĨ (Đào Thị Mỹ Linh)
    // =========================================================================
    @Nested
    @DisplayName("UC02 - Tra cứu Chuyên khoa & Bác sĩ (1 N / 1 A / 1 B)")
    class UC02_SearchSpecialtyAndDoctorTests {

        @Mock private DoctorRepository doctorRepository;
        @Mock private UserRepository userRepository;
        @Mock private SpecialtyRepository specialtyRepository;
        @Mock private PasswordEncoder passwordEncoder;
        @Mock private DoctorReviewRepository doctorReviewRepository;

        @InjectMocks private DoctorServiceImpl doctorService;

        @Test
        @DisplayName("UC02-N [Normal]: Tìm kiếm bác sĩ theo từ khóa chuyên khoa hợp lệ")
        void uc02_Normal_searchDoctorsByKeywordSuccess() {
            User docUser = User.builder().id(2L).fullName("BS. Nguyễn Minh Khoa").email("khoa@youmed.vn").role(Role.DOCTOR).build();
            Specialty spec = Specialty.builder().id(1L).name("Tim mạch").active(true).build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).specialty(spec).consultationFee(250000.0).active(true).build();

            when(doctorReviewRepository.getAllDoctorsRatingSummary())
                    .thenReturn(Collections.singletonList(new Object[]{1L, 4.8, 12L}));
            when(doctorRepository.searchDoctorsWithCorrectRole(eq("Tim mạch"), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(doctor)));

            Page<DoctorResponse> result = doctorService.searchDoctors("Tim mạch", 0, 10, "fullName", "ASC");
            assertEquals(1, result.getTotalElements());
            assertEquals("BS. Nguyễn Minh Khoa", result.getContent().get(0).getFullName());
            assertEquals("Tim mạch", result.getContent().get(0).getSpecialty().getName());
        }

        @Test
        @DisplayName("UC02-A [Abnormal]: Tra cứu chi tiết bác sĩ với ID không tồn tại")
        void uc02_Abnormal_getDoctorByNonExistentIdThrowsNotFound() {
            when(doctorRepository.findById(999L)).thenReturn(Optional.empty());

            ResourceNotFoundException ex = assertThrows(
                    ResourceNotFoundException.class,
                    () -> doctorService.getDoctorById(999L)
            );
            assertEquals("Doctor not found", ex.getMessage());
        }

        @Test
        @DisplayName("UC02-B [Boundary]: Tìm kiếm với từ khóa trống/khoảng trắng trả về danh sách mặc định")
        void uc02_Boundary_blankKeywordReturnsAllDoctors() {
            User docUser = User.builder().id(3L).fullName("BS. Lê Hoàng Nam").email("nam@youmed.vn").role(Role.DOCTOR).build();
            Doctor doctor = Doctor.builder().id(2L).user(docUser).consultationFee(200000.0).active(true).build();

            when(doctorReviewRepository.getAllDoctorsRatingSummary()).thenReturn(Collections.emptyList());
            when(doctorRepository.findAllDoctorsWithCorrectRole(any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(doctor)));

            Page<DoctorResponse> result = doctorService.searchDoctors("   ", 0, 10, "id", "DESC");
            assertEquals(1, result.getTotalElements());
            verify(doctorRepository, times(1)).findAllDoctorsWithCorrectRole(any(Pageable.class));
            verify(doctorRepository, never()).searchDoctorsWithCorrectRole(anyString(), any(Pageable.class));
        }
    }

    // =========================================================================
    // 3. UC03: ĐẶT LỊCH KHÁM TRỰC TUYẾN & KHÓA LẠC QUAN (Đào Thị Mỹ Linh)
    // =========================================================================
    @Nested
    @DisplayName("UC03 - Đặt lịch khám trực tuyến & Khóa lạc quan (1 N / 1 A / 1 B)")
    class UC03_OnlineBookingTests {

        @Mock private AppointmentRepository appointmentRepository;
        @Mock private UserRepository userRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private TimeSlotRepository timeSlotRepository;
        @Mock private InvoiceService invoiceService;
        @Mock private InvoiceRepository invoiceRepository;
        @Mock private DoctorReviewRepository doctorReviewRepository;
        @Mock private JdbcTemplate jdbcTemplate;

        @InjectMocks private AppointmentServiceImpl appointmentService;

        private TimeSlot buildValidTimeSlot(boolean booked, LocalDateTime startTime) {
            User docUser = User.builder().id(2L).fullName("BS. Trần Văn Hùng").email("hung@youmed.vn").role(Role.DOCTOR).build();
            Specialty spec = Specialty.builder().id(1L).name("Nội tổng quát").build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).specialty(spec).active(true).consultationFee(200000.0).build();
            DoctorSchedule schedule = DoctorSchedule.builder()
                    .id(1L).doctor(doctor).active(true).status(ScheduleStatus.APPROVED).build();
            return TimeSlot.builder()
                    .id(100L).doctorSchedule(schedule)
                    .startDateTime(startTime).endDateTime(startTime.plusMinutes(30))
                    .booked(booked).active(true).version(0L).build();
        }

        @Test
        @DisplayName("UC03-N [Normal]: Đặt lịch thành công với khung giờ còn trống hợp lệ")
        void uc03_Normal_createAppointmentSuccess() {
            mockAuth("patient@youmed.vn");
            User patient = User.builder().id(5L).fullName("Nguyễn Thị Mai").email("patient@youmed.vn").role(Role.PATIENT).build();
            TimeSlot slot = buildValidTimeSlot(false, LocalDateTime.now().plusHours(4));

            CreateAppointmentRequest req = new CreateAppointmentRequest();
            req.setTimeSlotId(100L);
            req.setReason("Đau đầu kéo dài 3 ngày");

            when(userRepository.findByEmail("patient@youmed.vn")).thenReturn(Optional.of(patient));
            when(timeSlotRepository.findById(100L)).thenReturn(Optional.of(slot));
            when(appointmentRepository.existsByPatientIdAndTimeSlotStartDateTimeAndStatusNot(
                    eq(5L), eq(slot.getStartDateTime()), eq(AppointmentStatus.CANCELLED))).thenReturn(false);
            when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
                Appointment a = inv.getArgument(0);
                a.setId(50L);
                return a;
            });

            AppointmentResponse res = appointmentService.createAppointment(req);
            assertEquals(AppointmentStatus.PENDING, res.getStatus());
            assertTrue(slot.getBooked());
            verify(timeSlotRepository, times(1)).save(slot);
        }

        @Test
        @DisplayName("UC03-A [Abnormal]: Đặt trùng khung giờ đã có người đặt bị từ chối")
        void uc03_Abnormal_doubleBookingRejected() {
            mockAuth("patient2@youmed.vn");
            User patient2 = User.builder().id(6L).email("patient2@youmed.vn").role(Role.PATIENT).build();
            TimeSlot alreadyBookedSlot = buildValidTimeSlot(true, LocalDateTime.now().plusHours(4));

            CreateAppointmentRequest req = new CreateAppointmentRequest();
            req.setTimeSlotId(100L);
            req.setReason("Khám định kỳ");

            when(userRepository.findByEmail("patient2@youmed.vn")).thenReturn(Optional.of(patient2));
            when(timeSlotRepository.findById(100L)).thenReturn(Optional.of(alreadyBookedSlot));

            DuplicateResourceException ex = assertThrows(
                    DuplicateResourceException.class,
                    () -> appointmentService.createAppointment(req)
            );
            assertTrue(ex.getMessage().contains("Khung giờ này đã có người đặt"));
            verify(appointmentRepository, never()).save(any());
        }

        @Test
        @DisplayName("UC03-B [Boundary]: Đặt lịch sát giờ khám (< 30 phút) bị chặn")
        void uc03_Boundary_bookingLessThan30MinutesBeforeStartRejected() {
            mockAuth("patient@youmed.vn");
            User patient = User.builder().id(5L).email("patient@youmed.vn").role(Role.PATIENT).build();
            TimeSlot tooSoonSlot = buildValidTimeSlot(false, LocalDateTime.now().plusMinutes(15));

            CreateAppointmentRequest req = new CreateAppointmentRequest();
            req.setTimeSlotId(100L);
            req.setReason("Khám gấp");

            when(userRepository.findByEmail("patient@youmed.vn")).thenReturn(Optional.of(patient));
            when(timeSlotRepository.findById(100L)).thenReturn(Optional.of(tooSoonSlot));

            BadRequestException ex = assertThrows(
                    BadRequestException.class,
                    () -> appointmentService.createAppointment(req)
            );
            assertTrue(ex.getMessage().contains("ít nhất 30 phút"));
            verify(appointmentRepository, never()).save(any());
        }
    }

    // =========================================================================
    // 4. UC04: ĐĂNG KÝ & PHÊ DUYỆT LỊCH TRỰC (Đào Thị Mỹ Linh)
    // =========================================================================
    @Nested
    @DisplayName("UC04 - Đăng ký & Phê duyệt lịch trực (1 N / 1 A / 1 B)")
    class UC04_DoctorScheduleAndApprovalTests {

        @Mock private DoctorScheduleRepository doctorScheduleRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private UserRepository userRepository;
        @Mock private SpecialtyRepository specialtyRepository;
        @Mock private TimeSlotService timeSlotService;
        @Mock private TimeSlotRepository timeSlotRepository;

        @InjectMocks private DoctorScheduleServiceImpl doctorScheduleService;
        @InjectMocks private DepartmentManagerServiceImpl departmentManagerService;

        @Test
        @DisplayName("UC04-N [Normal]: Bác sĩ đăng ký ca trực 08:00-12:00 và Trưởng khoa phê duyệt thành công")
        void uc04_Normal_createAndApproveScheduleSuccess() {
            // 1. Bác sĩ tạo ca trực hợp lệ 08:00 - 12:00
            mockAuth("doctor@youmed.vn");
            User docUser = User.builder().id(2L).fullName("BS. Phạm Minh").email("doctor@youmed.vn").role(Role.DOCTOR).build();
            Specialty spec = Specialty.builder().id(1L).name("Nội tổng quát").build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).specialty(spec).build();

            DoctorScheduleRequest req = new DoctorScheduleRequest();
            req.setDoctorId(1L);
            req.setWorkingDate(LocalDate.now().plusDays(1));
            req.setStartTime(LocalTime.of(8, 0));
            req.setEndTime(LocalTime.of(12, 0));

            when(userRepository.findByEmail("doctor@youmed.vn")).thenReturn(Optional.of(docUser));
            when(doctorRepository.findByUserId(2L)).thenReturn(Optional.of(doctor));
            when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
            when(doctorScheduleRepository.findByDoctorIdAndWorkingDate(1L, req.getWorkingDate())).thenReturn(Optional.empty());
            when(doctorScheduleRepository.save(any(DoctorSchedule.class))).thenAnswer(inv -> {
                DoctorSchedule s = inv.getArgument(0);
                s.setId(10L);
                return s;
            });

            DoctorScheduleResponse created = doctorScheduleService.createSchedule(req);
            assertEquals(ScheduleStatus.PENDING, created.getStatus());
            verify(timeSlotService, times(1)).generateTimeSlots(any(DoctorSchedule.class));

            // 2. Trưởng khoa phê duyệt ca trực
            mockAuth("manager@youmed.vn");
            User manager = User.builder().id(9L).email("manager@youmed.vn").role(Role.DEPARTMENT_MANAGER).build();
            DoctorSchedule pendingSchedule = DoctorSchedule.builder()
                    .id(10L).doctor(doctor).workingDate(req.getWorkingDate())
                    .startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(12, 0))
                    .status(ScheduleStatus.PENDING).active(true).build();

            when(userRepository.findByEmail("manager@youmed.vn")).thenReturn(Optional.of(manager));
            when(specialtyRepository.findByManagerId(9L)).thenReturn(Optional.of(spec));
            when(doctorScheduleRepository.findById(10L)).thenReturn(Optional.of(pendingSchedule));

            DoctorScheduleResponse approved = departmentManagerService.approveSchedule(10L);
            assertEquals(ScheduleStatus.APPROVED, approved.getStatus());
        }

        @Test
        @DisplayName("UC04-A [Abnormal]: Giờ kết thúc sớm hơn giờ bắt đầu (11:00 -> 09:00) bị từ chối")
        void uc04_Abnormal_endTimeBeforeStartTimeRejected() {
            mockAuth("doctor@youmed.vn");
            User docUser = User.builder().id(2L).email("doctor@youmed.vn").role(Role.DOCTOR).build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).build();

            DoctorScheduleRequest req = new DoctorScheduleRequest();
            req.setDoctorId(1L);
            req.setWorkingDate(LocalDate.now().plusDays(1));
            req.setStartTime(LocalTime.of(11, 0));
            req.setEndTime(LocalTime.of(9, 0));

            when(userRepository.findByEmail("doctor@youmed.vn")).thenReturn(Optional.of(docUser));
            when(doctorRepository.findByUserId(2L)).thenReturn(Optional.of(doctor));

            IllegalArgumentException ex = assertThrows(
                    IllegalArgumentException.class,
                    () -> doctorScheduleService.createSchedule(req)
            );
            assertEquals("End time must be after start time", ex.getMessage());
            verify(doctorScheduleRepository, never()).save(any());
        }

        @Test
        @DisplayName("UC04-B [Boundary]: Từ chối lịch trực khi lịch không còn trạng thái PENDING bị chặn")
        void uc04_Boundary_rejectNonPendingScheduleRejected() {
            mockAuth("manager@youmed.vn");
            User manager = User.builder().id(9L).email("manager@youmed.vn").role(Role.DEPARTMENT_MANAGER).build();
            Specialty spec = Specialty.builder().id(1L).name("Nội tổng quát").build();
            Doctor doctor = Doctor.builder().id(1L).specialty(spec).build();
            DoctorSchedule approvedSchedule = DoctorSchedule.builder()
                    .id(10L).doctor(doctor).status(ScheduleStatus.APPROVED).build();

            RejectScheduleRequest rejectReq = new RejectScheduleRequest();
            rejectReq.setReason("Trùng lịch hội chẩn");

            when(userRepository.findByEmail("manager@youmed.vn")).thenReturn(Optional.of(manager));
            when(specialtyRepository.findByManagerId(9L)).thenReturn(Optional.of(spec));
            when(doctorScheduleRepository.findById(10L)).thenReturn(Optional.of(approvedSchedule));

            BadRequestException ex = assertThrows(
                    BadRequestException.class,
                    () -> departmentManagerService.rejectSchedule(10L, rejectReq)
            );
            assertEquals("Schedule is not in PENDING state", ex.getMessage());
        }
    }

    // =========================================================================
    // 5. UC07: TIẾP NHẬN & CHECK-IN TẠI QUẦY (Võ Ngọc Thúy Vy)
    // =========================================================================
    @Nested
    @DisplayName("UC07 - Tiếp nhận & Check-in tại quầy (1 N / 1 A / 1 B)")
    class UC07_ReceptionCheckInTests {

        @Mock private AppointmentRepository appointmentRepository;
        @Mock private UserRepository userRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private TimeSlotRepository timeSlotRepository;
        @Mock private InvoiceService invoiceService;
        @Mock private InvoiceRepository invoiceRepository;
        @Mock private DoctorReviewRepository doctorReviewRepository;
        @Mock private JdbcTemplate jdbcTemplate;

        @InjectMocks private AppointmentServiceImpl appointmentService;

        private Appointment buildAppointment(Long id, AppointmentStatus status) {
            User patient = User.builder().id(5L).fullName("Lê Thị Hoa").phone("0909123456").build();
            User docUser = User.builder().id(2L).fullName("BS. Nguyễn An").build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).consultationFee(250000.0).build();
            return Appointment.builder()
                    .id(id).patient(patient).doctor(doctor)
                    .appointmentTime(LocalDateTime.now().plusHours(1))
                    .status(status).build();
        }

        @Test
        @DisplayName("UC07-N [Normal]: Check-in lịch hẹn hợp lệ và tự động phát sinh hóa đơn viện phí")
        void uc07_Normal_checkInSuccessAndAutoCreatesInvoice() {
            Appointment appt = buildAppointment(20L, AppointmentStatus.CONFIRMED);

            when(appointmentRepository.findById(20L)).thenReturn(Optional.of(appt));
            when(invoiceRepository.findByAppointmentId(20L)).thenReturn(Collections.emptyList());

            AppointmentResponse res = appointmentService.checkInPatient(20L);
            assertEquals(AppointmentStatus.CHECKED_IN, res.getStatus());
            verify(invoiceService, times(1)).createInvoice(
                    eq(5L), eq(20L), eq(BigDecimal.valueOf(250000.0)),
                    eq(InvoiceType.CONSULTATION), anyString()
            );
        }

        @Test
        @DisplayName("UC07-A [Abnormal]: Check-in trên lịch hẹn đã COMPLETED bị chặn")
        void uc07_Abnormal_checkInCompletedAppointmentRejected() {
            Appointment completedAppt = buildAppointment(21L, AppointmentStatus.COMPLETED);
            when(appointmentRepository.findById(21L)).thenReturn(Optional.of(completedAppt));

            BadRequestException ex = assertThrows(
                    BadRequestException.class,
                    () -> appointmentService.checkInPatient(21L)
            );
            assertEquals("Can only check in PENDING or CONFIRMED appointments", ex.getMessage());
            verify(invoiceService, never()).createInvoice(any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("UC07-B [Boundary]: Tìm kiếm mã lịch hẹn có ký tự '#' và khoảng trắng được chuẩn hóa an toàn")
        void uc07_Boundary_searchAppointmentsNormalizesAmbiguousKeyword() {
            Appointment appt = buildAppointment(12L, AppointmentStatus.PENDING);
            when(appointmentRepository.searchAppointments(eq("12"), eq(""), isNull(), isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(appt)));

            Page<AppointmentResponse> res = appointmentService.getAllAppointments(" #12 ", "ALL", "", 0, 10, "id", "DESC");
            assertEquals(1, res.getTotalElements());
            assertEquals(12L, res.getContent().get(0).getId());
        }
    }

    // =========================================================================
    // 6. UC08: KHÁM BỆNH & KÊ ĐƠN THUỐC ĐIỆN TỬ (Võ Ngọc Thúy Vy)
    // =========================================================================
    @Nested
    @DisplayName("UC08 - Khám bệnh & Kê đơn thuốc điện tử (1 N / 1 A / 1 B)")
    class UC08_ExaminationAndPrescriptionTests {

        @Mock private MedicalRecordRepository medicalRecordRepository;
        @Mock private AppointmentRepository appointmentRepository;
        @Mock private PrescriptionRepository prescriptionRepository;
        @Mock private UserRepository userRepository;
        @Mock private DoctorRepository doctorRepository;

        @InjectMocks private MedicalRecordServiceImpl medicalRecordService;
        @InjectMocks private PrescriptionServiceImpl prescriptionService;

        @Test
        @DisplayName("UC08-N [Normal]: Bác sĩ lưu bệnh án điện tử và kê đơn thuốc thành công")
        void uc08_Normal_createMedicalRecordAndPrescriptionSuccess() {
            mockAuth("doctor@youmed.vn");
            User docUser = User.builder().id(2L).fullName("BS. Võ Văn Kiệt").email("doctor@youmed.vn").role(Role.DOCTOR).build();
            User patient = User.builder().id(5L).fullName("Trần Minh Tuấn").build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).build();
            Appointment appt = Appointment.builder().id(30L).doctor(doctor).patient(patient).status(AppointmentStatus.CHECKED_IN).build();

            MedicalRecordCreateRequest mrReq = new MedicalRecordCreateRequest();
            mrReq.setAppointmentId(30L);
            mrReq.setSymptoms("Đau thượng vị, ợ chua");
            mrReq.setDiagnosis("Viêm loét dạ dày tá tràng");
            mrReq.setNotes("Kiêng đồ cay nóng");

            MedicalRecord savedMr = MedicalRecord.builder()
                    .id(100L).appointment(appt).diagnosis(mrReq.getDiagnosis())
                    .symptoms(mrReq.getSymptoms()).notes(mrReq.getNotes()).build();

            when(userRepository.findByEmail("doctor@youmed.vn")).thenReturn(Optional.of(docUser));
            when(doctorRepository.findByUserId(2L)).thenReturn(Optional.of(doctor));
            when(appointmentRepository.findById(30L)).thenReturn(Optional.of(appt));
            when(medicalRecordRepository.existsByAppointmentId(30L)).thenReturn(false);
            when(medicalRecordRepository.save(any(MedicalRecord.class))).thenReturn(savedMr);

            MedicalRecordResponse mrRes = medicalRecordService.createMedicalRecord(mrReq);
            assertEquals("Viêm loét dạ dày tá tràng", mrRes.getDiagnosis());

            CreatePrescriptionItemRequest item = CreatePrescriptionItemRequest.builder()
                    .medicineName("Omeprazole 20mg").dosage("1 viên").frequency("2 lần/ngày")
                    .duration("14 ngày").instruction("Uống trước ăn 30 phút").build();
            CreatePrescriptionRequest rxReq = CreatePrescriptionRequest.builder()
                    .medicalRecordId(100L).note("Tái khám sau 2 tuần").items(List.of(item)).build();

            when(medicalRecordRepository.findById(100L)).thenReturn(Optional.of(savedMr));
            when(prescriptionRepository.existsByMedicalRecordId(100L)).thenReturn(false);
            when(prescriptionRepository.save(any(Prescription.class))).thenAnswer(inv -> {
                Prescription p = inv.getArgument(0);
                p.setId(200L);
                return p;
            });

            PrescriptionResponse rxRes = prescriptionService.createPrescription(rxReq);
            assertEquals(1, rxRes.getItems().size());
            assertEquals("Omeprazole 20mg", rxRes.getItems().get(0).getMedicineName());
        }

        @Test
        @DisplayName("UC08-A [Abnormal]: Tạo trùng hồ sơ bệnh án cho ca khám đã có EMR bị chặn")
        void uc08_Abnormal_duplicateMedicalRecordRejected() {
            mockAuth("doctor@youmed.vn");
            User docUser = User.builder().id(2L).email("doctor@youmed.vn").role(Role.DOCTOR).build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).build();
            Appointment appt = Appointment.builder().id(30L).doctor(doctor).build();

            MedicalRecordCreateRequest mrReq = new MedicalRecordCreateRequest();
            mrReq.setAppointmentId(30L);
            mrReq.setDiagnosis("Cảm cúm");

            when(userRepository.findByEmail("doctor@youmed.vn")).thenReturn(Optional.of(docUser));
            when(doctorRepository.findByUserId(2L)).thenReturn(Optional.of(doctor));
            when(appointmentRepository.findById(30L)).thenReturn(Optional.of(appt));
            when(medicalRecordRepository.existsByAppointmentId(30L)).thenReturn(true);

            BadRequestException ex = assertThrows(
                    BadRequestException.class,
                    () -> medicalRecordService.createMedicalRecord(mrReq)
            );
            assertEquals("Medical record already exists for this appointment", ex.getMessage());
        }

        @Test
        @DisplayName("UC08-B [Boundary]: Bệnh nhân chỉ theo dõi, tạo đơn thuốc không có thuốc (items rỗng) vẫn hợp lệ")
        void uc08_Boundary_prescriptionWithEmptyItemsAllowed() {
            mockAuth("doctor@youmed.vn");
            User docUser = User.builder().id(2L).email("doctor@youmed.vn").role(Role.DOCTOR).build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).build();
            Appointment appt = Appointment.builder().id(31L).doctor(doctor).build();
            MedicalRecord mr = MedicalRecord.builder().id(101L).appointment(appt).diagnosis("Sức khỏe bình thường").build();

            CreatePrescriptionRequest rxReq = CreatePrescriptionRequest.builder()
                    .medicalRecordId(101L).note("Theo dõi tại nhà, không cần dùng thuốc").items(Collections.emptyList()).build();

            when(userRepository.findByEmail("doctor@youmed.vn")).thenReturn(Optional.of(docUser));
            when(doctorRepository.findByUserId(2L)).thenReturn(Optional.of(doctor));
            when(medicalRecordRepository.findById(101L)).thenReturn(Optional.of(mr));
            when(prescriptionRepository.existsByMedicalRecordId(101L)).thenReturn(false);
            when(prescriptionRepository.save(any(Prescription.class))).thenAnswer(inv -> {
                Prescription p = inv.getArgument(0);
                p.setId(201L);
                return p;
            });

            PrescriptionResponse rxRes = prescriptionService.createPrescription(rxReq);
            assertNotNull(rxRes);
            assertTrue(rxRes.getItems().isEmpty());
        }
    }

    // =========================================================================
    // 7. AI: YOUMED CHATBOT AI - TƯ VẤN TRIỆU CHỨNG (Đào Thị Mỹ Linh)
    // =========================================================================
    @Nested
    @DisplayName("AI - YouMed Chatbot AI Tư vấn triệu chứng (1 N / 1 A / 1 B)")
    class AI_ChatbotTests {

        @Mock private SpecialtyRepository specialtyRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private SymptomRepository symptomRepository;
        @Mock private TimeSlotRepository timeSlotRepository;
        @Mock private GeminiAiService geminiAiService;
        @Mock private UserRepository userRepository;
        @Mock private AppointmentRepository appointmentRepository;
        @Mock private MedicalRecordRepository medicalRecordRepository;
        @Mock private PrescriptionRepository prescriptionRepository;

        @InjectMocks private AiChatServiceImpl aiChatService;

        @Test
        @DisplayName("AI-N [Normal]: Mô tả triệu chứng đau thượng vị, ợ chua -> Gợi ý khoa Tiêu hóa & bác sĩ")
        void ai_Normal_clearSymptomsSuggestsGastroenterology() {
            Specialty gastro = Specialty.builder().id(3L).name("Tiêu hóa").description("Khám bệnh dạ dày, tiêu hóa").build();
            User docUser = User.builder().id(7L).fullName("BS. CKII Nguyễn Văn Tiêu").build();
            Doctor doc = Doctor.builder().id(7L).user(docUser).specialty(gastro).consultationFee(300000.0).active(true).build();

            when(specialtyRepository.findAll()).thenReturn(List.of(gastro));
            when(doctorRepository.findByActiveWithCorrectRole(eq(true), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(doc)));
            when(symptomRepository.findAll()).thenReturn(Collections.emptyList());
            when(geminiAiService.isAvailable()).thenReturn(true);
            when(geminiAiService.consultMedicalQuery(anyString(), nullable(Specialty.class), anyList(), anyList()))
                    .thenReturn(new GeminiAiService.ConsultationResult(
                            "Tiêu hóa",
                            "Triệu chứng đau thượng vị và ợ chua thường liên quan đến dạ dày. Bạn nên khám chuyên khoa Tiêu hóa."
                    ));

            AiChatResponse res = aiChatService.processChat(
                    AiChatRequest.builder().message("Tôi bị đau quặn bụng thượng vị, ợ chua nhiều ngày sau khi ăn").build()
            );

            assertEquals("SYMPTOM_ADVICE", res.getIntent());
            assertNotNull(res.getSuggestedSpecialty());
            assertEquals("Tiêu hóa", res.getSuggestedSpecialty().getName());
            assertEquals(1, res.getSuggestedDoctors().size());
        }

        @Test
        @DisplayName("AI-A [Abnormal]: Câu hỏi ngoài phạm vi y tế -> AI lịch sự từ chối và giữ vai trò Trợ lý Y tế")
        void ai_Abnormal_offTopicQueryPolitelyRefused() {
            Specialty internal = Specialty.builder().id(1L).name("Nội khoa").build();

            when(specialtyRepository.findAll()).thenReturn(List.of(internal));
            when(doctorRepository.findByActiveWithCorrectRole(eq(true), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(Collections.emptyList()));
            when(symptomRepository.findAll()).thenReturn(Collections.emptyList());
            when(geminiAiService.isAvailable()).thenReturn(true);
            when(geminiAiService.consultMedicalQuery(anyString(), nullable(Specialty.class), anyList(), anyList()))
                    .thenReturn(new GeminiAiService.ConsultationResult(
                            null,
                            "Xin lỗi, tôi là Trợ lý Y tế YouMed nên chỉ hỗ trợ tư vấn sức khỏe và đặt lịch khám bệnh."
                    ));

            AiChatResponse res = aiChatService.processChat(
                    AiChatRequest.builder().message("Hãy làm giúp tôi một bài thơ hoặc giải bài toán này").build()
            );

            assertNotNull(res.getReply());
            assertTrue(res.getReply().contains("Trợ lý Y tế"), "Actual reply: " + res.getReply());
        }

        @Test
        @DisplayName("AI-B [Boundary]: Nhập thông điệp ngắn/mơ hồ ('đau') -> Phản hồi hỏi thêm triệu chứng")
        void ai_Boundary_shortAmbiguousMessagePromptsForDetails() {
            Specialty internal = Specialty.builder().id(1L).name("Nội khoa").build();

            when(specialtyRepository.findAll()).thenReturn(List.of(internal));
            when(doctorRepository.findByActiveWithCorrectRole(eq(true), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(Collections.emptyList()));
            when(symptomRepository.findAll()).thenReturn(Collections.emptyList());

            AiChatResponse res = aiChatService.processChat(
                    AiChatRequest.builder().message("đau").build()
            );

            assertNotNull(res.getReply());
            assertNotNull(res.getQuickSuggestions());
            assertFalse(res.getQuickSuggestions().isEmpty());
        }
    }

    // =========================================================================
    // 8. MỤC 5.2.7: KIỂM THỬ ĐỒNG THỜI (CONCURRENCY TEST - 20 LUỒNG ĐỒNG THỜI)
    // =========================================================================
    @Nested
    @DisplayName("5.2.7 - Kiểm thử đồng thời (Concurrency Test) cơ chế Khóa lạc quan")
    class Section527_ConcurrencyBookingTests {

        @Mock private AppointmentRepository appointmentRepository;
        @Mock private UserRepository userRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private TimeSlotRepository timeSlotRepository;
        @Mock private InvoiceService invoiceService;
        @Mock private InvoiceRepository invoiceRepository;
        @Mock private DoctorReviewRepository doctorReviewRepository;
        @Mock private JdbcTemplate jdbcTemplate;

        @InjectMocks private AppointmentServiceImpl appointmentService;

        @Test
        @DisplayName("5.2.7 [Concurrency]: 20 luồng đồng thời đặt 1 khung giờ -> Chỉ 1 thành công, 19 bị từ chối")
        void section527_20ConcurrentThreadsBookingSameSlot_OnlyOneSucceeds() throws InterruptedException {
            int threadCount = 20;
            User docUser = User.builder().id(2L).fullName("BS. Trần Văn Hùng").email("hung@youmed.vn").role(Role.DOCTOR).build();
            Specialty spec = Specialty.builder().id(1L).name("Nội tổng quát").build();
            Doctor doctor = Doctor.builder().id(1L).user(docUser).specialty(spec).active(true).consultationFee(200000.0).build();
            DoctorSchedule schedule = DoctorSchedule.builder().id(1L).doctor(doctor).active(true).status(ScheduleStatus.APPROVED).build();
            LocalDateTime slotTime = LocalDateTime.now().plusHours(4);

            // Atomic lock simulates PostgreSQL @Version Optimistic Locking check on commit
            AtomicBoolean slotClaimed = new AtomicBoolean(false);
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger conflictCount = new AtomicInteger(0);

            lenient().when(userRepository.findByEmail(anyString())).thenAnswer(inv -> {
                String mail = inv.getArgument(0);
                long uid = Math.abs(mail.hashCode()) + 100L;
                return Optional.of(User.builder().id(uid).fullName("Patient " + uid).email(mail).role(Role.PATIENT).build());
            });
            lenient().when(timeSlotRepository.findById(100L)).thenAnswer(inv ->
                    Optional.of(TimeSlot.builder()
                            .id(100L).doctorSchedule(schedule)
                            .startDateTime(slotTime).endDateTime(slotTime.plusMinutes(30))
                            .booked(slotClaimed.get()).active(true).version(slotClaimed.get() ? 1L : 0L).build())
            );
            lenient().when(appointmentRepository.existsByPatientIdAndTimeSlotStartDateTimeAndStatusNot(anyLong(), any(), any()))
                    .thenReturn(false);
            lenient().when(appointmentRepository.save(any(Appointment.class))).thenAnswer(inv -> {
                Appointment a = inv.getArgument(0);
                a.setId(500L);
                return a;
            });
            lenient().when(timeSlotRepository.save(any(TimeSlot.class))).thenAnswer(inv -> {
                if (!slotClaimed.compareAndSet(false, true)) {
                    throw new DuplicateResourceException("Khung giờ này đã có người đặt, vui lòng chọn giờ khác");
                }
                return inv.getArgument(0);
            });

            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            CountDownLatch readyLatch = new CountDownLatch(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            for (int i = 0; i < threadCount; i++) {
                final int idx = i;
                executor.submit(() -> {
                    try {
                        mockAuth("patient" + idx + "@youmed.vn");
                        CreateAppointmentRequest req = new CreateAppointmentRequest();
                        req.setTimeSlotId(100L);
                        req.setReason("Đặt lịch đồng thời #" + idx);

                        readyLatch.countDown();
                        startLatch.await();

                        appointmentService.createAppointment(req);
                        successCount.incrementAndGet();
                    } catch (DuplicateResourceException ex) {
                        conflictCount.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        SecurityContextHolder.clearContext();
                        doneLatch.countDown();
                    }
                });
            }

            assertTrue(readyLatch.await(5, TimeUnit.SECONDS));
            startLatch.countDown();
            assertTrue(doneLatch.await(10, TimeUnit.SECONDS));
            executor.shutdown();

            assertEquals(1, successCount.get(), "Chỉ được phép duy nhất 1 luồng đặt lịch thành công");
            assertEquals(19, conflictCount.get(), "19 luồng còn lại phải bị từ chối do xung đột khung giờ");
        }
    }

    // =========================================================================
    // 9. MỤC 5.2.8: ĐÁNH GIÁ ĐỘ CHÍNH XÁC GỢI Ý CHUYÊN KHOA CỦA CHATBOT AI (30 CÂU)
    // =========================================================================
    @Nested
    @DisplayName("5.2.8 - Đánh giá độ chính xác gợi ý chuyên khoa của Chatbot AI (30 mẫu)")
    class Section528_ChatbotAccuracyEvaluationTests {

        @Mock private SpecialtyRepository specialtyRepository;
        @Mock private DoctorRepository doctorRepository;
        @Mock private SymptomRepository symptomRepository;
        @Mock private TimeSlotRepository timeSlotRepository;
        @Mock private GeminiAiService geminiAiService;
        @Mock private UserRepository userRepository;
        @Mock private AppointmentRepository appointmentRepository;
        @Mock private MedicalRecordRepository medicalRecordRepository;
        @Mock private PrescriptionRepository prescriptionRepository;

        @InjectMocks private AiChatServiceImpl aiChatService;

        @Test
        @DisplayName("5.2.8 [AI Accuracy]: Chạy thật 30 câu triệu chứng qua bộ phân loại chuyên khoa của AiChatServiceImpl")
        void section528_evaluate30SymptomQueriesAcross10Specialties() {
            List<Specialty> specialties = List.of(
                    Specialty.builder().id(1L).name("Tiêu hóa - Gan mật").build(),
                    Specialty.builder().id(2L).name("Tim mạch").build(),
                    Specialty.builder().id(3L).name("Tai Mũi Họng").build(),
                    Specialty.builder().id(4L).name("Da liễu").build(),
                    Specialty.builder().id(5L).name("Cơ xương khớp").build(),
                    Specialty.builder().id(6L).name("Thần kinh").build(),
                    Specialty.builder().id(7L).name("Nhi khoa").build(),
                    Specialty.builder().id(8L).name("Mắt").build(),
                    Specialty.builder().id(9L).name("Sản phụ khoa").build(),
                    Specialty.builder().id(10L).name("Nội khoa").build(),
                    Specialty.builder().id(11L).name("Hô hấp").build(),
                    Specialty.builder().id(12L).name("Truyền nhiễm").build()
            );

            when(specialtyRepository.findAll()).thenReturn(specialties);
            when(doctorRepository.findByActiveWithCorrectRole(eq(true), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(Collections.emptyList()));
            when(symptomRepository.findAll()).thenReturn(Collections.emptyList());
            // Chạy thật 100% qua thuật toán phân loại triệu chứng nội bộ (không mock đáp án)
            when(geminiAiService.isAvailable()).thenReturn(false);

            // 30 câu mô tả triệu chứng thực tế trên 10 chuyên khoa (3 câu/chuyên khoa)
            Map<String, String> groundTruth = new LinkedHashMap<>();
            groundTruth.put("Đau quặn bụng thượng vị, ợ chua sau ăn", "Tiêu hóa - Gan mật");
            groundTruth.put("Tiêu chảy kéo dài và buồn nôn", "Tiêu hóa - Gan mật");
            groundTruth.put("Tức ngực nhẹ sau khi ăn no", "Tiêu hóa - Gan mật");
            groundTruth.put("Đau thắt ngực trái, khó thở khi gắng sức", "Tim mạch");
            groundTruth.put("Huyết áp tăng cao, hồi hộp đánh trống ngực", "Tim mạch");
            groundTruth.put("Nhịp tim đập nhanh bất thường về đêm", "Tim mạch");
            groundTruth.put("Đau họng, khàn tiếng và nuốt vướng", "Tai Mũi Họng");
            groundTruth.put("Nghẹt mũi kéo dài, đau nhức vùng xoang trán", "Tai Mũi Họng");
            groundTruth.put("Ù tai và đau nhức bên trong tai phải", "Tai Mũi Họng");
            groundTruth.put("Nổi mẩn đỏ ngứa khắp tay chân", "Da liễu");
            groundTruth.put("Mụn trứng cá viêm nặng ở vùng mặt", "Da liễu");
            groundTruth.put("Da đầu bong tróc vảy trắng và ngứa", "Da liễu");
            groundTruth.put("Đau khớp gối khi leo cầu thang", "Cơ xương khớp");
            groundTruth.put("Đau thắt lưng lan xuống chân tê bì", "Cơ xương khớp");
            groundTruth.put("Sưng đau các khớp ngón tay buổi sáng", "Cơ xương khớp");
            groundTruth.put("Đau nửa đầu dữ dội kèm sợ ánh sáng", "Thần kinh");
            groundTruth.put("Mất ngủ kinh niên và hay quên", "Thần kinh");
            groundTruth.put("Đau đầu kèm mệt mỏi kéo dài", "Thần kinh");
            groundTruth.put("Bé 3 tuổi sốt cao 39 độ và ho đờm", "Nhi khoa");
            groundTruth.put("Trẻ sơ sinh biếng ăn, quấy khóc về đêm", "Nhi khoa");
            groundTruth.put("Bé bị phát ban đỏ sau khi hạ sốt", "Nhi khoa");
            groundTruth.put("Mắt đỏ, cộm và chảy nhiều nước mắt", "Mắt");
            groundTruth.put("Nhìn mờ đột ngột và mỏi mắt khi đọc", "Mắt");
            groundTruth.put("Mí mắt bị sưng đau nổi lẹo", "Mắt");
            groundTruth.put("Trễ kinh 2 tuần và đau lâm râm bụng dưới", "Sản phụ khoa");
            groundTruth.put("Khám thai định kỳ tuần thứ 12", "Sản phụ khoa");
            groundTruth.put("Rối loạn kinh nguyệt kéo dài nhiều tháng", "Sản phụ khoa");
            groundTruth.put("Khám sức khỏe tổng quát định kỳ hàng năm", "Nội khoa");
            groundTruth.put("Sốt nhẹ, chán ăn và sụt cân không rõ nguyên nhân", "Nội khoa");
            groundTruth.put("Cảm thấy mệt mỏi suy nhược cơ thể kéo dài", "Nội khoa");

            int correct = 0;
            for (Map.Entry<String, String> entry : groundTruth.entrySet()) {
                AiChatResponse res = aiChatService.processChat(AiChatRequest.builder().message(entry.getKey()).build());
                if (res.getSuggestedSpecialty() != null
                        && entry.getValue().equalsIgnoreCase(res.getSuggestedSpecialty().getName())) {
                    correct++;
                }
            }

            double accuracy = (correct * 100.0) / groundTruth.size();
            assertEquals(30, groundTruth.size());
            assertTrue(accuracy >= 90.0, "Độ chính xác thực tế đạt " + correct + "/30 (" + accuracy + "%)");
        }
    }
}
