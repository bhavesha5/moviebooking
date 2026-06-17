package com.moviebooking.service;

import com.moviebooking.dto.request.RefundRuleRequest;
import com.moviebooking.entity.Booking;
import com.moviebooking.entity.RefundPolicy;
import com.moviebooking.entity.Show;
import com.moviebooking.exception.ResourceNotFoundException;
import com.moviebooking.repository.RefundPolicyRepository;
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
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundServiceTest {

    @Mock
    private RefundPolicyRepository refundPolicyRepository;

    @InjectMocks
    private RefundService refundService;

    @Captor
    private ArgumentCaptor<List<RefundPolicy>> policiesCaptor;

    private List<RefundPolicy> standardPolicies;
    private RefundPolicy fullRefundRule;
    private RefundPolicy partialRefundRule;
    private RefundPolicy noRefundRule;

    @BeforeEach
    void setUp() {
        fullRefundRule = RefundPolicy.builder()
                .id(1L)
                .name("standard")
                .isDefault(false)
                .hoursBeforeShowMin(24)
                .hoursBeforeShowMax(Integer.MAX_VALUE)
                .refundPercentage(new BigDecimal("100.00"))
                .active(true)
                .build();

        partialRefundRule = RefundPolicy.builder()
                .id(2L)
                .name("standard")
                .isDefault(false)
                .hoursBeforeShowMin(4)
                .hoursBeforeShowMax(24)
                .refundPercentage(new BigDecimal("50.00"))
                .active(true)
                .build();

        noRefundRule = RefundPolicy.builder()
                .id(3L)
                .name("standard")
                .isDefault(false)
                .hoursBeforeShowMin(0)
                .hoursBeforeShowMax(4)
                .refundPercentage(new BigDecimal("0.00"))
                .active(true)
                .build();

        standardPolicies = List.of(fullRefundRule, partialRefundRule, noRefundRule);
    }

    @Test
    @DisplayName("should_createRefundPolicyWithRules_when_validRequestProvided")
    void createRefundPolicy_success() {
        // Arrange
        String policyName = "premium";
        boolean isDefault = false;

        List<RefundRuleRequest> rules = List.of(
                RefundRuleRequest.builder()
                        .hoursBeforeShowMin(12)
                        .hoursBeforeShowMax(Integer.MAX_VALUE)
                        .refundPercentage(new BigDecimal("100.00"))
                        .build(),
                RefundRuleRequest.builder()
                        .hoursBeforeShowMin(0)
                        .hoursBeforeShowMax(12)
                        .refundPercentage(new BigDecimal("50.00"))
                        .build()
        );

        List<RefundPolicy> savedPolicies = List.of(
                RefundPolicy.builder()
                        .id(10L).name(policyName).isDefault(false)
                        .hoursBeforeShowMin(12).hoursBeforeShowMax(Integer.MAX_VALUE)
                        .refundPercentage(new BigDecimal("100.00")).active(true).build(),
                RefundPolicy.builder()
                        .id(11L).name(policyName).isDefault(false)
                        .hoursBeforeShowMin(0).hoursBeforeShowMax(12)
                        .refundPercentage(new BigDecimal("50.00")).active(true).build()
        );

        when(refundPolicyRepository.saveAll(anyList())).thenReturn(savedPolicies);

        // Act
        List<RefundPolicy> result = refundService.createRefundPolicy(policyName, isDefault, rules);

        // Assert
        assertThat(result).hasSize(2);
        assertThat(result).extracting(RefundPolicy::getName).containsOnly("premium");

        verify(refundPolicyRepository).saveAll(policiesCaptor.capture());
        List<RefundPolicy> capturedPolicies = policiesCaptor.getValue();
        assertThat(capturedPolicies).hasSize(2);
        assertThat(capturedPolicies.get(0).getHoursBeforeShowMin()).isEqualTo(12);
        assertThat(capturedPolicies.get(0).getRefundPercentage()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(capturedPolicies.get(1).getHoursBeforeShowMin()).isEqualTo(0);
        assertThat(capturedPolicies.get(1).getRefundPercentage()).isEqualByComparingTo(new BigDecimal("50.00"));
    }

    @Test
    @DisplayName("should_returnFullRefundAmount_when_cancellation24HoursBeforeShow")
    void calculateRefund_fullRefund() {
        // Arrange
        LocalDateTime showStartTime = LocalDateTime.now().plusHours(48);
        Show show = Show.builder()
                .id(1L)
                .startTime(showStartTime)
                .refundPolicyName("standard")
                .build();

        Booking booking = Booking.builder()
                .id(1L)
                .show(show)
                .finalAmount(new BigDecimal("1000.00"))
                .build();

        when(refundPolicyRepository.findByNameAndActiveTrue("standard")).thenReturn(standardPolicies);

        // Act
        BigDecimal refundAmount = refundService.calculateRefund(booking, show);

        // Assert
        // 48 hours before show -> fullRefundRule (min=24, max=MAX_VALUE) -> 100% of 1000 = 1000
        assertThat(refundAmount).isEqualByComparingTo(new BigDecimal("1000.00"));
    }

    @Test
    @DisplayName("should_returnPartialRefundAmount_when_cancellation4To24HoursBeforeShow")
    void calculateRefund_partialRefund() {
        // Arrange
        LocalDateTime showStartTime = LocalDateTime.now().plusHours(12);
        Show show = Show.builder()
                .id(1L)
                .startTime(showStartTime)
                .refundPolicyName("standard")
                .build();

        Booking booking = Booking.builder()
                .id(1L)
                .show(show)
                .finalAmount(new BigDecimal("1000.00"))
                .build();

        when(refundPolicyRepository.findByNameAndActiveTrue("standard")).thenReturn(standardPolicies);

        // Act
        BigDecimal refundAmount = refundService.calculateRefund(booking, show);

        // Assert
        // 12 hours before show -> partialRefundRule (min=4, max=24) -> 50% of 1000 = 500
        assertThat(refundAmount).isEqualByComparingTo(new BigDecimal("500.00"));
    }

    @Test
    @DisplayName("should_returnZeroRefund_when_cancellationLessThan4HoursBeforeShow")
    void calculateRefund_noRefund() {
        // Arrange
        LocalDateTime showStartTime = LocalDateTime.now().plusHours(2);
        Show show = Show.builder()
                .id(1L)
                .startTime(showStartTime)
                .refundPolicyName("standard")
                .build();

        Booking booking = Booking.builder()
                .id(1L)
                .show(show)
                .finalAmount(new BigDecimal("1000.00"))
                .build();

        when(refundPolicyRepository.findByNameAndActiveTrue("standard")).thenReturn(standardPolicies);

        // Act
        BigDecimal refundAmount = refundService.calculateRefund(booking, show);

        // Assert
        // 2 hours before show -> noRefundRule (min=0, max=4) -> 0% of 1000 = 0
        assertThat(refundAmount).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("should_useDefaultPolicy_when_showHasNoPolicyName")
    void calculateRefund_defaultPolicy() {
        // Arrange
        LocalDateTime showStartTime = LocalDateTime.now().plusHours(48);
        Show show = Show.builder()
                .id(1L)
                .startTime(showStartTime)
                .refundPolicyName(null)
                .build();

        Booking booking = Booking.builder()
                .id(1L)
                .show(show)
                .finalAmount(new BigDecimal("800.00"))
                .build();

        RefundPolicy defaultPolicy = RefundPolicy.builder()
                .id(20L)
                .name("default-policy")
                .isDefault(true)
                .hoursBeforeShowMin(24)
                .hoursBeforeShowMax(Integer.MAX_VALUE)
                .refundPercentage(new BigDecimal("75.00"))
                .active(true)
                .build();

        List<RefundPolicy> defaultPolicies = List.of(defaultPolicy);

        // show has no refundPolicyName -> empty list -> falls back to default
        when(refundPolicyRepository.findFirstByIsDefaultTrueAndActiveTrue()).thenReturn(Optional.of(defaultPolicy));
        when(refundPolicyRepository.findByNameAndActiveTrue("default-policy")).thenReturn(defaultPolicies);

        // Act
        BigDecimal refundAmount = refundService.calculateRefund(booking, show);

        // Assert
        // 48 hours before show -> defaultPolicy rule (min=24, max=MAX_VALUE) -> 75% of 800 = 600
        assertThat(refundAmount).isEqualByComparingTo(new BigDecimal("600.00"));

        verify(refundPolicyRepository).findFirstByIsDefaultTrueAndActiveTrue();
        verify(refundPolicyRepository).findByNameAndActiveTrue("default-policy");
    }

    @Test
    @DisplayName("should_softDeleteAllPolicyRules_when_policyNameExists")
    void deleteRefundPolicy_success() {
        // Arrange
        String policyName = "standard";
        when(refundPolicyRepository.findByNameAndActiveTrue(policyName)).thenReturn(standardPolicies);
        when(refundPolicyRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        refundService.deleteRefundPolicy(policyName);

        // Assert
        verify(refundPolicyRepository).saveAll(policiesCaptor.capture());
        List<RefundPolicy> capturedPolicies = policiesCaptor.getValue();
        assertThat(capturedPolicies).hasSize(3);
        assertThat(capturedPolicies).allMatch(p -> !p.getActive());
    }
}
