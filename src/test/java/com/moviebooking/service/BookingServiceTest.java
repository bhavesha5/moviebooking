package com.moviebooking.service;

import com.moviebooking.entity.*;
import com.moviebooking.enums.BookingStatus;
import com.moviebooking.enums.PaymentStatus;
import com.moviebooking.enums.SeatStatus;
import com.moviebooking.enums.SeatType;
import com.moviebooking.event.BookingCancelledEvent;
import com.moviebooking.event.BookingConfirmedEvent;
import com.moviebooking.exception.BookingNotAllowedException;
import com.moviebooking.exception.HoldExpiredException;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.exception.SeatUnavailableException;
import com.moviebooking.repository.BookingRepository;
import com.moviebooking.repository.PaymentRepository;
import com.moviebooking.repository.ShowSeatRepository;
import com.moviebooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private ShowService showService;

    @Mock
    private SeatLockService seatLockService;

    @Mock
    private DiscountService discountService;

    @Mock
    private PaymentService paymentService;

    @Mock
    private RefundService refundService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private ShowSeatRepository showSeatRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private BookingService bookingService;

    @Captor
    private ArgumentCaptor<List<ShowSeat>> showSeatsCaptor;

    @Captor
    private ArgumentCaptor<Booking> bookingCaptor;

    // Common test data
    private User user;
    private Movie movie;
    private Theater theater;
    private Screen screen;
    private Show show;
    private Seat seat1;
    private Seat seat2;
    private ShowSeat showSeat1;
    private ShowSeat showSeat2;
    private List<Long> seatIds;
    private Booking booking;
    private Payment payment;

    private static final Long USER_ID = 1L;
    private static final Long SHOW_ID = 10L;
    private static final Long BOOKING_ID = 100L;
    private static final Long SEAT_ID_1 = 201L;
    private static final Long SEAT_ID_2 = 202L;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(USER_ID)
                .name("Test User")
                .email("test@example.com")
                .phone("1234567890")
                .build();

        movie = Movie.builder()
                .id(1L)
                .title("Test Movie")
                .durationMinutes(120)
                .language("English")
                .genre("Action")
                .releaseDate(LocalDate.of(2026, 1, 1))
                .build();

        theater = Theater.builder()
                .id(1L)
                .name("Test Theater")
                .address("123 Main St")
                .build();

        screen = Screen.builder()
                .id(1L)
                .name("Screen 1")
                .theater(theater)
                .totalRows(10)
                .totalColumns(15)
                .build();

        show = Show.builder()
                .id(SHOW_ID)
                .movie(movie)
                .screen(screen)
                .startTime(LocalDateTime.now().plusDays(1))
                .endTime(LocalDateTime.now().plusDays(1).plusMinutes(120))
                .pricingTierName("standard")
                .refundPolicyName("flexible")
                .active(true)
                .build();

        seat1 = Seat.builder()
                .id(SEAT_ID_1)
                .screen(screen)
                .rowLabel("A")
                .colNumber(1)
                .seatType(SeatType.REGULAR)
                .build();

        seat2 = Seat.builder()
                .id(SEAT_ID_2)
                .screen(screen)
                .rowLabel("A")
                .colNumber(2)
                .seatType(SeatType.PREMIUM)
                .build();

        showSeat1 = ShowSeat.builder()
                .id(301L)
                .show(show)
                .seat(seat1)
                .status(SeatStatus.AVAILABLE)
                .price(new BigDecimal("200.00"))
                .build();

        showSeat2 = ShowSeat.builder()
                .id(302L)
                .show(show)
                .seat(seat2)
                .status(SeatStatus.AVAILABLE)
                .price(new BigDecimal("350.00"))
                .build();

        seatIds = List.of(SEAT_ID_1, SEAT_ID_2);

        booking = Booking.builder()
                .id(BOOKING_ID)
                .user(user)
                .show(show)
                .status(BookingStatus.CONFIRMED)
                .totalAmount(new BigDecimal("550.00"))
                .discountAmount(BigDecimal.ZERO)
                .finalAmount(new BigDecimal("550.00"))
                .bookingTime(LocalDateTime.now())
                .build();

        payment = Payment.builder()
                .id(1L)
                .booking(booking)
                .amount(new BigDecimal("550.00"))
                .paymentMethod("CREDIT_CARD")
                .status(PaymentStatus.COMPLETED)
                .transactionId("txn-123-abc")
                .paymentTime(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // holdSeats tests
    // =========================================================================
    @Nested
    @DisplayName("holdSeats")
    class HoldSeatsTests {

        @Test
        @DisplayName("should_holdSeatsSuccessfully_when_seatsAreAvailable")
        void should_holdSeatsSuccessfully_when_seatsAreAvailable() {
            // Arrange
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_1)).thenReturn(false);
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_2)).thenReturn(false);
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(seatLockService.getSoftLockTtlSeconds()).thenReturn(600);

            // Act
            var result = bookingService.holdSeats(SHOW_ID, seatIds, USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getShowId()).isEqualTo(SHOW_ID);
            assertThat(result.getHeldSeats()).containsExactly(SEAT_ID_1, SEAT_ID_2);
            assertThat(result.getHoldExpiresInSeconds()).isEqualTo(600);
            assertThat(result.getMessage()).isEqualTo("Seats held successfully");

            verify(seatLockService).releaseUserLocksForShow(SHOW_ID, USER_ID, seatIds);
            verify(seatLockService).lockSeat(SHOW_ID, SEAT_ID_1, USER_ID);
            verify(seatLockService).lockSeat(SHOW_ID, SEAT_ID_2, USER_ID);
        }

        @Test
        @DisplayName("should_throwSeatUnavailableException_when_seatAlreadyLockedByAnotherUser")
        void should_throwSeatUnavailableException_when_seatAlreadyLockedByAnotherUser() {
            // Arrange
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_1)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("currently held by another user");

            verify(seatLockService, never()).lockSeat(anyLong(), anyLong(), anyLong());
        }

        @Test
        @DisplayName("should_throwSeatUnavailableException_when_seatStatusIsNotAvailable")
        void should_throwSeatUnavailableException_when_seatStatusIsNotAvailable() {
            // Arrange
            showSeat1.setStatus(SeatStatus.BOOKED);
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("is not available");

            verify(seatLockService, never()).lockSeat(anyLong(), anyLong(), anyLong());
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_showIsNotActive")
        void should_throwBookingNotAllowedException_when_showIsNotActive() {
            // Arrange
            show.setActive(false);
            when(showService.getShowById(SHOW_ID)).thenReturn(show);

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("no longer active");
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_showHasAlreadyStarted")
        void should_throwBookingNotAllowedException_when_showHasAlreadyStarted() {
            // Arrange
            show.setStartTime(LocalDateTime.now().minusHours(1));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("already started");
        }

        @Test
        @DisplayName("should_throwSeatUnavailableException_when_seatNotFoundForShow")
        void should_throwSeatUnavailableException_when_seatNotFoundForShow() {
            // Arrange
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            // Return only 1 seat when 2 were requested
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("One or more seats not found");
        }

        @Test
        @DisplayName("should_rollbackLocksAndThrow_when_lockAcquisitionFailsPartway")
        void should_rollbackLocksAndThrow_when_lockAcquisitionFailsPartway() {
            // Arrange
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_1)).thenReturn(false);
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_2)).thenReturn(false);
            // First seat locks successfully, second fails
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(false);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> bookingService.holdSeats(SHOW_ID, seatIds, USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("Failed to acquire lock for seat " + SEAT_ID_2);

            // Verify the first lock was rolled back
            verify(seatLockService).releaseLock(SHOW_ID, SEAT_ID_1);
        }

        @Test
        @DisplayName("should_allowHold_when_seatIsLockedByTheSameUser")
        void should_allowHold_when_seatIsLockedByTheSameUser() {
            // Arrange
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(showSeatRepository.findByShowIdAndSeatIdIn(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            // Seat 1 is already locked by the same user
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_1)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLocked(SHOW_ID, SEAT_ID_2)).thenReturn(false);
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.lockSeat(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(seatLockService.getSoftLockTtlSeconds()).thenReturn(600);

            // Act
            var result = bookingService.holdSeats(SHOW_ID, seatIds, USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getHeldSeats()).containsExactly(SEAT_ID_1, SEAT_ID_2);
        }
    }

    // =========================================================================
    // confirmBooking tests
    // =========================================================================
    @Nested
    @DisplayName("confirmBooking")
    class ConfirmBookingTests {

        @Test
        @DisplayName("should_confirmBookingSuccessfully_when_holdIsValidAndSeatsAvailable")
        void should_confirmBookingSuccessfully_when_holdIsValidAndSeatsAvailable() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
                Booking saved = invocation.getArgument(0);
                saved.setId(BOOKING_ID);
                return saved;
            });
            when(paymentService.processPayment(any(Booking.class), eq("CREDIT_CARD")))
                    .thenReturn(payment);
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.confirmBooking(SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(BOOKING_ID);
            assertThat(result.getStatus()).isEqualTo("CONFIRMED");
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("550.00"));
            assertThat(result.getDiscountAmount()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("550.00"));
            assertThat(result.getPayment()).isNotNull();
            assertThat(result.getPayment().getTransactionId()).isEqualTo("txn-123-abc");
            assertThat(result.getSeats()).hasSize(2);

            // Verify saveAll called twice (first PENDING, then BOOKED)
            verify(showSeatRepository, times(2)).saveAll(anyList());
            // After full flow, seats end up BOOKED with booking attached
            assertThat(showSeat1.getStatus()).isEqualTo(SeatStatus.BOOKED);
            assertThat(showSeat2.getStatus()).isEqualTo(SeatStatus.BOOKED);
            assertThat(showSeat1.getBooking()).isNotNull();
            assertThat(showSeat2.getBooking()).isNotNull();

            // Verify Redis locks extended then released
            verify(seatLockService).extendLock(SHOW_ID, SEAT_ID_1, USER_ID);
            verify(seatLockService).extendLock(SHOW_ID, SEAT_ID_2, USER_ID);
            verify(seatLockService).releaseAllLocksForShow(SHOW_ID, seatIds);

            // Verify event published
            verify(eventPublisher).publishEvent(any(BookingConfirmedEvent.class));

            // Verify audit log
            verify(auditLogService).log(eq(USER_ID), eq(com.moviebooking.enums.AuditAction.BOOKING_CREATED),
                    eq("Booking"), eq(BOOKING_ID), anyString());
        }

        @Test
        @DisplayName("should_throwHoldExpiredException_when_redisLockNotHeldByUser")
        void should_throwHoldExpiredException_when_redisLockNotHeldByUser() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(false);

            // Act & Assert
            assertThatThrownBy(() -> bookingService.confirmBooking(
                    SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID))
                    .isInstanceOf(HoldExpiredException.class)
                    .hasMessageContaining("Hold expired for seat " + SEAT_ID_1);

            verify(bookingRepository, never()).save(any(Booking.class));
            verify(paymentService, never()).processPayment(any(), anyString());
        }

        @Test
        @DisplayName("should_applyDiscount_when_validDiscountCodeProvided")
        void should_applyDiscount_when_validDiscountCodeProvided() {
            // Arrange
            String discountCode = "SAVE20";
            BigDecimal discountAmount = new BigDecimal("110.00");
            DiscountCode discountCodeEntity = DiscountCode.builder()
                    .id(1L)
                    .code(discountCode)
                    .currentUses(5)
                    .build();

            DiscountService.DiscountResult discountResult =
                    new DiscountService.DiscountResult(discountAmount, discountCodeEntity);

            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(discountService.validateAndApplyDiscount(eq(discountCode), any(BigDecimal.class)))
                    .thenReturn(discountResult);
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
                Booking saved = invocation.getArgument(0);
                saved.setId(BOOKING_ID);
                return saved;
            });
            when(paymentService.processPayment(any(Booking.class), eq("CREDIT_CARD")))
                    .thenReturn(payment);
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.confirmBooking(
                    SHOW_ID, seatIds, discountCode, "CREDIT_CARD", USER_ID);

            // Assert
            assertThat(result).isNotNull();

            // Verify discount was applied via the booking saved
            verify(bookingRepository).save(bookingCaptor.capture());
            Booking savedBooking = bookingCaptor.getValue();
            assertThat(savedBooking.getTotalAmount()).isEqualByComparingTo(new BigDecimal("550.00"));
            assertThat(savedBooking.getDiscountAmount()).isEqualByComparingTo(discountAmount);
            assertThat(savedBooking.getFinalAmount()).isEqualByComparingTo(new BigDecimal("440.00"));
            assertThat(savedBooking.getDiscountCode()).isEqualTo(discountCodeEntity);

            verify(discountService).validateAndApplyDiscount(eq(discountCode), eq(new BigDecimal("550.00")));
        }

        @Test
        @DisplayName("should_throwSeatUnavailableException_when_seatNoLongerAvailableInDB")
        void should_throwSeatUnavailableException_when_seatNoLongerAvailableInDB() {
            // Arrange
            showSeat1.setStatus(SeatStatus.BOOKED);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.confirmBooking(
                    SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("is no longer available");

            verify(bookingRepository, never()).save(any(Booking.class));
        }

        @Test
        @DisplayName("should_throwSeatUnavailableException_when_seatCountMismatchDuringConfirm")
        void should_throwSeatUnavailableException_when_seatCountMismatchDuringConfirm() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            // Return only 1 seat when 2 expected (pessimistic lock query)
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.confirmBooking(
                    SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID))
                    .isInstanceOf(SeatUnavailableException.class)
                    .hasMessageContaining("One or more seats not found");
        }

        @Test
        @DisplayName("should_notApplyDiscount_when_discountCodeIsNull")
        void should_notApplyDiscount_when_discountCodeIsNull() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
                Booking saved = invocation.getArgument(0);
                saved.setId(BOOKING_ID);
                return saved;
            });
            when(paymentService.processPayment(any(Booking.class), eq("UPI")))
                    .thenReturn(payment);
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.confirmBooking(SHOW_ID, seatIds, null, "UPI", USER_ID);

            // Assert
            verify(discountService, never()).validateAndApplyDiscount(anyString(), any(BigDecimal.class));
            verify(bookingRepository).save(bookingCaptor.capture());
            Booking savedBooking = bookingCaptor.getValue();
            assertThat(savedBooking.getDiscountAmount()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(savedBooking.getDiscountCode()).isNull();
        }

        @Test
        @DisplayName("should_notApplyDiscount_when_discountCodeIsBlank")
        void should_notApplyDiscount_when_discountCodeIsBlank() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
                Booking saved = invocation.getArgument(0);
                saved.setId(BOOKING_ID);
                return saved;
            });
            when(paymentService.processPayment(any(Booking.class), eq("CREDIT_CARD")))
                    .thenReturn(payment);
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.confirmBooking(SHOW_ID, seatIds, "   ", "CREDIT_CARD", USER_ID);

            // Assert
            verify(discountService, never()).validateAndApplyDiscount(anyString(), any(BigDecimal.class));
        }

        @Test
        @DisplayName("should_throwResourceNotFoundException_when_userNotFound")
        void should_throwResourceNotFoundException_when_userNotFound() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> bookingService.confirmBooking(
                    SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("User not found");
        }

        @Test
        @DisplayName("should_updateShowSeatStatusToBooked_when_bookingConfirmed")
        void should_updateShowSeatStatusToBooked_when_bookingConfirmed() {
            // Arrange
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_1, USER_ID)).thenReturn(true);
            when(seatLockService.isLockedByUser(SHOW_ID, SEAT_ID_2, USER_ID)).thenReturn(true);
            when(showSeatRepository.findByShowIdAndSeatIdInForUpdate(SHOW_ID, seatIds))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
            when(showService.getShowById(SHOW_ID)).thenReturn(show);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> {
                Booking saved = invocation.getArgument(0);
                saved.setId(BOOKING_ID);
                return saved;
            });
            when(paymentService.processPayment(any(Booking.class), eq("CREDIT_CARD")))
                    .thenReturn(payment);
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            bookingService.confirmBooking(SHOW_ID, seatIds, null, "CREDIT_CARD", USER_ID);

            // Assert - second saveAll call should have BOOKED status
            verify(showSeatRepository, times(2)).saveAll(showSeatsCaptor.capture());
            List<ShowSeat> secondSave = showSeatsCaptor.getAllValues().get(1);
            assertThat(secondSave).allMatch(ss -> ss.getStatus() == SeatStatus.BOOKED);
            assertThat(secondSave).allMatch(ss -> ss.getBooking() != null);
        }
    }

    // =========================================================================
    // cancelBooking tests
    // =========================================================================
    @Nested
    @DisplayName("cancelBooking")
    class CancelBookingTests {

        @Test
        @DisplayName("should_cancelBookingSuccessfully_when_validOwnerAndConfirmedStatus")
        void should_cancelBookingSuccessfully_when_validOwnerAndConfirmedStatus() {
            // Arrange
            BigDecimal refundAmount = new BigDecimal("412.50");
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(refundService.calculateRefund(booking, show)).thenReturn(refundAmount);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(paymentRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(payment));
            when(paymentService.processRefund(payment, refundAmount)).thenReturn(payment);

            // Act
            var result = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getBookingId()).isEqualTo(BOOKING_ID);
            assertThat(result.getStatus()).isEqualTo("CANCELLED");
            assertThat(result.getRefundAmount()).isEqualByComparingTo(refundAmount);
            assertThat(result.getReason()).isEqualTo("Cancelled by user");
            assertThat(result.getCancellationTime()).isNotNull();
            // refund percentage: 412.50 * 100 / 550.00 = 75.00
            assertThat(result.getRefundPercentage()).isEqualByComparingTo(new BigDecimal("75.00"));

            // Verify booking status updated
            verify(bookingRepository).save(bookingCaptor.capture());
            Booking savedBooking = bookingCaptor.getValue();
            assertThat(savedBooking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(savedBooking.getCancellationTime()).isNotNull();

            // Verify seats released to AVAILABLE
            verify(showSeatRepository).saveAll(showSeatsCaptor.capture());
            List<ShowSeat> releasedSeats = showSeatsCaptor.getValue();
            assertThat(releasedSeats).allMatch(ss -> ss.getStatus() == SeatStatus.AVAILABLE);
            assertThat(releasedSeats).allMatch(ss -> ss.getBooking() == null);

            // Verify refund processed
            verify(paymentService).processRefund(payment, refundAmount);

            // Verify event published
            verify(eventPublisher).publishEvent(any(BookingCancelledEvent.class));

            // Verify audit log
            verify(auditLogService).log(eq(USER_ID), eq(com.moviebooking.enums.AuditAction.BOOKING_CANCELLED),
                    eq("Booking"), eq(BOOKING_ID), contains("refund amount"));
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_userDoesNotOwnBooking")
        void should_throwBookingNotAllowedException_when_userDoesNotOwnBooking() {
            // Arrange
            Long otherUserId = 999L;
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, otherUserId))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("does not belong to this user");

            verify(refundService, never()).calculateRefund(any(), any());
            verify(paymentService, never()).processRefund(any(), any());
        }

        @Test
        @DisplayName("should_throwResourceNotFoundException_when_bookingDoesNotExist")
        void should_throwResourceNotFoundException_when_bookingDoesNotExist() {
            // Arrange
            when(bookingRepository.findById(999L)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> bookingService.cancelBooking(999L, USER_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("Booking not found with id: 999");
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_bookingIsNotConfirmed")
        void should_throwBookingNotAllowedException_when_bookingIsNotConfirmed() {
            // Arrange
            booking.setStatus(BookingStatus.CANCELLED);
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, USER_ID))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("not in CONFIRMED status");
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_showHasAlreadyStarted")
        void should_throwBookingNotAllowedException_when_showHasAlreadyStarted() {
            // Arrange
            show.setStartTime(LocalDateTime.now().minusHours(1));
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.cancelBooking(BOOKING_ID, USER_ID))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("show that has already started");
        }

        @Test
        @DisplayName("should_decrementDiscountCodeUsage_when_bookingHadDiscountCode")
        void should_decrementDiscountCodeUsage_when_bookingHadDiscountCode() {
            // Arrange
            DiscountCode discountCodeEntity = DiscountCode.builder()
                    .id(1L)
                    .code("SAVE20")
                    .currentUses(5)
                    .build();
            booking.setDiscountCode(discountCodeEntity);
            booking.setDiscountAmount(new BigDecimal("110.00"));
            booking.setFinalAmount(new BigDecimal("440.00"));

            BigDecimal refundAmount = new BigDecimal("330.00");
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(refundService.calculateRefund(booking, show)).thenReturn(refundAmount);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(paymentRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(payment));
            when(paymentService.processRefund(payment, refundAmount)).thenReturn(payment);

            // Act
            bookingService.cancelBooking(BOOKING_ID, USER_ID);

            // Assert - discount code usage decremented from 5 to 4
            assertThat(discountCodeEntity.getCurrentUses()).isEqualTo(4);
        }

        @Test
        @DisplayName("should_computeZeroRefundPercentage_when_finalAmountIsZero")
        void should_computeZeroRefundPercentage_when_finalAmountIsZero() {
            // Arrange
            booking.setFinalAmount(BigDecimal.ZERO);
            BigDecimal refundAmount = BigDecimal.ZERO;

            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(refundService.calculateRefund(booking, show)).thenReturn(refundAmount);
            when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(showSeatRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
            when(paymentRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(payment));
            when(paymentService.processRefund(payment, refundAmount)).thenReturn(payment);

            // Act
            var result = bookingService.cancelBooking(BOOKING_ID, USER_ID);

            // Assert
            assertThat(result.getRefundPercentage()).isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    // =========================================================================
    // getBookingHistory tests
    // =========================================================================
    @Nested
    @DisplayName("getBookingHistory")
    class GetBookingHistoryTests {

        @Test
        @DisplayName("should_returnBookingHistory_when_userHasBookings")
        void should_returnBookingHistory_when_userHasBookings() {
            // Arrange
            Booking booking2 = Booking.builder()
                    .id(101L)
                    .user(user)
                    .show(show)
                    .status(BookingStatus.CANCELLED)
                    .totalAmount(new BigDecimal("200.00"))
                    .discountAmount(BigDecimal.ZERO)
                    .finalAmount(new BigDecimal("200.00"))
                    .bookingTime(LocalDateTime.now().minusDays(1))
                    .build();

            when(bookingRepository.findByUserIdOrderByBookingTimeDesc(USER_ID))
                    .thenReturn(List.of(booking, booking2));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(showSeatRepository.findByBookingId(101L))
                    .thenReturn(List.of(showSeat1));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));
            when(paymentRepository.findByBookingId(101L))
                    .thenReturn(Optional.empty());

            // Act
            var result = bookingService.getBookingHistory(USER_ID);

            // Assert
            assertThat(result).hasSize(2);
            assertThat(result.get(0).getId()).isEqualTo(BOOKING_ID);
            assertThat(result.get(0).getStatus()).isEqualTo("CONFIRMED");
            assertThat(result.get(0).getPayment()).isNotNull();
            assertThat(result.get(1).getId()).isEqualTo(101L);
            assertThat(result.get(1).getStatus()).isEqualTo("CANCELLED");
            assertThat(result.get(1).getPayment()).isNull();

            verify(bookingRepository).findByUserIdOrderByBookingTimeDesc(USER_ID);
        }

        @Test
        @DisplayName("should_returnEmptyList_when_userHasNoBookings")
        void should_returnEmptyList_when_userHasNoBookings() {
            // Arrange
            when(bookingRepository.findByUserIdOrderByBookingTimeDesc(USER_ID))
                    .thenReturn(Collections.emptyList());

            // Act
            var result = bookingService.getBookingHistory(USER_ID);

            // Assert
            assertThat(result).isEmpty();
            verify(bookingRepository).findByUserIdOrderByBookingTimeDesc(USER_ID);
        }
    }

    // =========================================================================
    // getBookingById tests
    // =========================================================================
    @Nested
    @DisplayName("getBookingById")
    class GetBookingByIdTests {

        @Test
        @DisplayName("should_returnBookingResponse_when_bookingExistsAndBelongsToUser")
        void should_returnBookingResponse_when_bookingExistsAndBelongsToUser() {
            // Arrange
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.getBookingById(BOOKING_ID, USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(BOOKING_ID);
            assertThat(result.getStatus()).isEqualTo("CONFIRMED");
            assertThat(result.getShow()).isNotNull();
            assertThat(result.getShow().getMovieTitle()).isEqualTo("Test Movie");
            assertThat(result.getShow().getTheaterName()).isEqualTo("Test Theater");
            assertThat(result.getShow().getScreenName()).isEqualTo("Screen 1");
            assertThat(result.getShow().getPricingTierName()).isEqualTo("standard");
            assertThat(result.getSeats()).hasSize(2);
            assertThat(result.getSeats().get(0).getRow()).isEqualTo("A");
            assertThat(result.getSeats().get(0).getCol()).isEqualTo(1);
            assertThat(result.getSeats().get(0).getType()).isEqualTo("REGULAR");
            assertThat(result.getSeats().get(0).getPrice()).isEqualByComparingTo(new BigDecimal("200.00"));
            assertThat(result.getTotalAmount()).isEqualByComparingTo(new BigDecimal("550.00"));
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("550.00"));
            assertThat(result.getPayment()).isNotNull();
            assertThat(result.getPayment().getTransactionId()).isEqualTo("txn-123-abc");
            assertThat(result.getPayment().getMethod()).isEqualTo("CREDIT_CARD");
            assertThat(result.getPayment().getStatus()).isEqualTo("COMPLETED");
            assertThat(result.getBookingTime()).isNotNull();

            verify(bookingRepository).findById(BOOKING_ID);
        }

        @Test
        @DisplayName("should_throwResourceNotFoundException_when_bookingDoesNotExist")
        void should_throwResourceNotFoundException_when_bookingDoesNotExist() {
            // Arrange
            when(bookingRepository.findById(999L)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> bookingService.getBookingById(999L, USER_ID))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("Booking not found with id: 999");
        }

        @Test
        @DisplayName("should_throwBookingNotAllowedException_when_bookingDoesNotBelongToUser")
        void should_throwBookingNotAllowedException_when_bookingDoesNotBelongToUser() {
            // Arrange
            Long otherUserId = 999L;
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

            // Act & Assert
            assertThatThrownBy(() -> bookingService.getBookingById(BOOKING_ID, otherUserId))
                    .isInstanceOf(BookingNotAllowedException.class)
                    .hasMessageContaining("does not belong to this user");
        }

        @Test
        @DisplayName("should_returnBookingWithNullPayment_when_noPaymentExists")
        void should_returnBookingWithNullPayment_when_noPaymentExists() {
            // Arrange
            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.empty());

            // Act
            var result = bookingService.getBookingById(BOOKING_ID, USER_ID);

            // Assert
            assertThat(result).isNotNull();
            assertThat(result.getPayment()).isNull();
        }

        @Test
        @DisplayName("should_includeDiscountCode_when_bookingHasDiscountApplied")
        void should_includeDiscountCode_when_bookingHasDiscountApplied() {
            // Arrange
            DiscountCode discountCodeEntity = DiscountCode.builder()
                    .id(1L)
                    .code("SAVE20")
                    .build();
            booking.setDiscountCode(discountCodeEntity);
            booking.setDiscountAmount(new BigDecimal("110.00"));
            booking.setFinalAmount(new BigDecimal("440.00"));

            when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
            when(showSeatRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(List.of(showSeat1, showSeat2));
            when(paymentRepository.findByBookingId(BOOKING_ID))
                    .thenReturn(Optional.of(payment));

            // Act
            var result = bookingService.getBookingById(BOOKING_ID, USER_ID);

            // Assert
            assertThat(result.getDiscountCode()).isEqualTo("SAVE20");
            assertThat(result.getDiscountAmount()).isEqualByComparingTo(new BigDecimal("110.00"));
            assertThat(result.getFinalAmount()).isEqualByComparingTo(new BigDecimal("440.00"));
        }
    }
}
