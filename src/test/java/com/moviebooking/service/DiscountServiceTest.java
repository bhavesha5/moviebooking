package com.moviebooking.service;

import com.moviebooking.dto.request.CreateDiscountCodeRequest;
import com.moviebooking.entity.DiscountCode;
import com.moviebooking.enums.DiscountType;
import com.moviebooking.exception.InvalidDiscountCodeException;
import com.moviebooking.repository.DiscountCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiscountServiceTest {

    @Mock
    private DiscountCodeRepository discountCodeRepository;

    @InjectMocks
    private DiscountService discountService;

    @Captor
    private ArgumentCaptor<DiscountCode> discountCodeCaptor;

    private DiscountCode percentageDiscount;
    private DiscountCode flatDiscount;

    @BeforeEach
    void setUp() {
        percentageDiscount = DiscountCode.builder()
                .id(1L)
                .code("SAVE20")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("20.00"))
                .maxUses(100)
                .currentUses(0)
                .validFrom(LocalDateTime.now().minusDays(1))
                .validUntil(LocalDateTime.now().plusDays(30))
                .minBookingAmount(new BigDecimal("500.00"))
                .maxDiscountAmount(new BigDecimal("200.00"))
                .active(true)
                .build();

        flatDiscount = DiscountCode.builder()
                .id(2L)
                .code("FLAT100")
                .discountType(DiscountType.FLAT)
                .discountValue(new BigDecimal("100.00"))
                .maxUses(50)
                .currentUses(0)
                .validFrom(LocalDateTime.now().minusDays(1))
                .validUntil(LocalDateTime.now().plusDays(30))
                .minBookingAmount(null)
                .maxDiscountAmount(null)
                .active(true)
                .build();
    }

    @Test
    @DisplayName("should_createDiscountCode_when_validRequestProvided")
    void createDiscountCode_success() {
        // Arrange
        CreateDiscountCodeRequest request = CreateDiscountCodeRequest.builder()
                .code("summer25")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("25.00"))
                .maxUses(200)
                .validFrom(LocalDateTime.of(2026, 6, 1, 0, 0))
                .validUntil(LocalDateTime.of(2026, 8, 31, 23, 59))
                .minBookingAmount(new BigDecimal("300.00"))
                .maxDiscountAmount(new BigDecimal("150.00"))
                .build();

        DiscountCode savedCode = DiscountCode.builder()
                .id(3L)
                .code("SUMMER25")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("25.00"))
                .maxUses(200)
                .currentUses(0)
                .validFrom(request.getValidFrom())
                .validUntil(request.getValidUntil())
                .minBookingAmount(new BigDecimal("300.00"))
                .maxDiscountAmount(new BigDecimal("150.00"))
                .active(true)
                .build();

        when(discountCodeRepository.save(any(DiscountCode.class))).thenReturn(savedCode);

        // Act
        DiscountCode result = discountService.createDiscountCode(request);

        // Assert
        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(3L);
        assertThat(result.getCode()).isEqualTo("SUMMER25");
        assertThat(result.getDiscountType()).isEqualTo(DiscountType.PERCENTAGE);
        assertThat(result.getDiscountValue()).isEqualByComparingTo(new BigDecimal("25.00"));

        verify(discountCodeRepository).save(discountCodeCaptor.capture());
        DiscountCode capturedCode = discountCodeCaptor.getValue();
        assertThat(capturedCode.getCode()).isEqualTo("SUMMER25");
        assertThat(capturedCode.getMaxUses()).isEqualTo(200);
    }

    @Test
    @DisplayName("should_applyPercentageDiscount_when_percentageCodeUsed")
    void validateAndApplyDiscount_percentage() {
        // Arrange
        BigDecimal totalAmount = new BigDecimal("1000.00");
        when(discountCodeRepository.findByCodeAndActiveTrue("SAVE20")).thenReturn(Optional.of(percentageDiscount));
        when(discountCodeRepository.save(any(DiscountCode.class))).thenReturn(percentageDiscount);

        // Act
        DiscountService.DiscountResult result = discountService.validateAndApplyDiscount("save20", totalAmount);

        // Assert
        // 20% of 1000 = 200, capped at maxDiscountAmount of 200
        assertThat(result.discountAmount()).isEqualByComparingTo(new BigDecimal("200.00"));
        assertThat(result.discountCode()).isEqualTo(percentageDiscount);

        verify(discountCodeRepository).save(discountCodeCaptor.capture());
        assertThat(discountCodeCaptor.getValue().getCurrentUses()).isEqualTo(1);
    }

    @Test
    @DisplayName("should_applyFlatDiscount_when_flatCodeUsed")
    void validateAndApplyDiscount_flat() {
        // Arrange
        BigDecimal totalAmount = new BigDecimal("800.00");
        when(discountCodeRepository.findByCodeAndActiveTrue("FLAT100")).thenReturn(Optional.of(flatDiscount));
        when(discountCodeRepository.save(any(DiscountCode.class))).thenReturn(flatDiscount);

        // Act
        DiscountService.DiscountResult result = discountService.validateAndApplyDiscount("flat100", totalAmount);

        // Assert
        assertThat(result.discountAmount()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(result.discountCode()).isEqualTo(flatDiscount);

        verify(discountCodeRepository).save(discountCodeCaptor.capture());
        assertThat(discountCodeCaptor.getValue().getCurrentUses()).isEqualTo(1);
    }

    @Test
    @DisplayName("should_throwInvalidDiscountCodeException_when_codeExpired")
    void validateAndApplyDiscount_expired() {
        // Arrange
        DiscountCode expiredCode = DiscountCode.builder()
                .id(4L)
                .code("EXPIRED10")
                .discountType(DiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10.00"))
                .currentUses(0)
                .validFrom(LocalDateTime.now().minusDays(60))
                .validUntil(LocalDateTime.now().minusDays(1))
                .active(true)
                .build();

        when(discountCodeRepository.findByCodeAndActiveTrue("EXPIRED10")).thenReturn(Optional.of(expiredCode));

        // Act & Assert
        assertThatThrownBy(() -> discountService.validateAndApplyDiscount("expired10", new BigDecimal("500.00")))
                .isInstanceOf(InvalidDiscountCodeException.class)
                .hasMessageContaining("not within validity period");

        verify(discountCodeRepository, never()).save(any(DiscountCode.class));
    }

    @Test
    @DisplayName("should_throwInvalidDiscountCodeException_when_maxUsesReached")
    void validateAndApplyDiscount_maxUsesReached() {
        // Arrange
        DiscountCode maxedOutCode = DiscountCode.builder()
                .id(5L)
                .code("MAXED")
                .discountType(DiscountType.FLAT)
                .discountValue(new BigDecimal("50.00"))
                .maxUses(10)
                .currentUses(10)
                .validFrom(LocalDateTime.now().minusDays(1))
                .validUntil(LocalDateTime.now().plusDays(30))
                .active(true)
                .build();

        when(discountCodeRepository.findByCodeAndActiveTrue("MAXED")).thenReturn(Optional.of(maxedOutCode));

        // Act & Assert
        assertThatThrownBy(() -> discountService.validateAndApplyDiscount("maxed", new BigDecimal("500.00")))
                .isInstanceOf(InvalidDiscountCodeException.class)
                .hasMessageContaining("maximum usage limit");

        verify(discountCodeRepository, never()).save(any(DiscountCode.class));
    }

    @Test
    @DisplayName("should_throwInvalidDiscountCodeException_when_totalBelowMinAmount")
    void validateAndApplyDiscount_belowMinAmount() {
        // Arrange
        // percentageDiscount has minBookingAmount = 500.00
        BigDecimal totalAmount = new BigDecimal("300.00");
        when(discountCodeRepository.findByCodeAndActiveTrue("SAVE20")).thenReturn(Optional.of(percentageDiscount));

        // Act & Assert
        assertThatThrownBy(() -> discountService.validateAndApplyDiscount("save20", totalAmount))
                .isInstanceOf(InvalidDiscountCodeException.class)
                .hasMessageContaining("Minimum booking amount");

        verify(discountCodeRepository, never()).save(any(DiscountCode.class));
    }

    @Test
    @DisplayName("should_deactivateDiscountCode_when_validCodeProvided")
    void deactivateDiscountCode_success() {
        // Arrange
        when(discountCodeRepository.findByCodeAndActiveTrue("SAVE20")).thenReturn(Optional.of(percentageDiscount));
        when(discountCodeRepository.save(any(DiscountCode.class))).thenReturn(percentageDiscount);

        // Act
        discountService.deactivateDiscountCode("save20");

        // Assert
        verify(discountCodeRepository).save(discountCodeCaptor.capture());
        DiscountCode capturedCode = discountCodeCaptor.getValue();
        assertThat(capturedCode.getActive()).isFalse();
    }
}
