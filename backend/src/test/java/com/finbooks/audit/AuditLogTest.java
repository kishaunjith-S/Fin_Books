package com.finbooks.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditLogTest {

    @Mock
    private AuditEventRepository repository;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-24T05:00:00Z"), ZoneOffset.UTC);

    @Test
    void moneyUsesIndianGrouping() {
        assertThat(AuditLog.money(new BigDecimal("0"))).isEqualTo("₹0.00");
        assertThat(AuditLog.money(new BigDecimal("999.5"))).isEqualTo("₹999.50");
        assertThat(AuditLog.money(new BigDecimal("1180"))).isEqualTo("₹1,180.00");
        assertThat(AuditLog.money(new BigDecimal("250000"))).isEqualTo("₹2,50,000.00");
        assertThat(AuditLog.money(new BigDecimal("12345678.9"))).isEqualTo("₹1,23,45,678.90");
        assertThat(AuditLog.money(new BigDecimal("123456789012.345"))).isEqualTo("₹1,23,45,67,89,012.35");
        assertThat(AuditLog.money(new BigDecimal("-1180"))).isEqualTo("-₹1,180.00");
    }

    @Test
    void recordsTheCurrentUserAndOrganization_atTheClocksTime() {
        AuditLog log = new AuditLog(repository, () -> 7L, () -> 42L, clock);

        log.record(AuditAction.INVOICE_ISSUED, AuditEntity.INVOICE, 9L, "Issued INV-0001");

        ArgumentCaptor<AuditEvent> saved = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).save(saved.capture());
        AuditEvent event = saved.getValue();
        assertThat(event.getOrganizationId()).isEqualTo(7L);
        assertThat(event.getUserId()).isEqualTo(42L);
        assertThat(event.getAction()).isEqualTo(AuditAction.INVOICE_ISSUED);
        assertThat(event.getEntityType()).isEqualTo(AuditEntity.INVOICE);
        assertThat(event.getEntityId()).isEqualTo(9L);
        assertThat(event.getCreatedAt()).isEqualTo(clock.instant());
    }

    @Test
    void aSummaryTooLongForTheColumnIsShortened() {
        AuditLog log = new AuditLog(repository, () -> 7L, () -> 42L, clock);

        log.record(AuditAction.EXPENSE_RECORDED, AuditEntity.EXPENSE, 1L, "x".repeat(500));

        ArgumentCaptor<AuditEvent> saved = ArgumentCaptor.forClass(AuditEvent.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getSummary()).hasSize(AuditLog.SUMMARY_MAX).endsWith("…");
    }
}
