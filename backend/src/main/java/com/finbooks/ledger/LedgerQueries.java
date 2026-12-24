package com.finbooks.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.finbooks.ledger.LedgerModels.LedgerLine;

/** Read-only ledger sums in SQL, like the reports (ADR 010). Every query filters on the organization. */
@Repository
class LedgerQueries {

    /** Debit and credit totals of one account up to a date. */
    record Totals(Long accountId, BigDecimal debits, BigDecimal credits) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    LedgerQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Every account of the organization with its totals of entries dated on or before asOf. */
    List<Totals> totalsAsOf(Long organizationId, LocalDate asOf) {
        return jdbc.query("""
                SELECT a.id, COALESCE(SUM(l.debit), 0) AS debits, COALESCE(SUM(l.credit), 0) AS credits
                FROM accounts a
                LEFT JOIN (journal_lines l JOIN journal_entries e
                               ON e.id = l.journal_entry_id AND e.entry_date <= CAST(:asOf AS date))
                       ON l.account_id = a.id
                WHERE a.organization_id = :org
                GROUP BY a.id""",
                new MapSqlParameterSource("org", organizationId).addValue("asOf", asOf),
                (row, n) -> new Totals(row.getLong("id"), row.getBigDecimal("debits"), row.getBigDecimal("credits")));
    }

    /** Every account with a line dated from..to, with its totals in that period (profit and loss). */
    List<Totals> totalsBetween(Long organizationId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT l.account_id, SUM(l.debit) AS debits, SUM(l.credit) AS credits
                FROM journal_lines l JOIN journal_entries e ON e.id = l.journal_entry_id
                WHERE l.organization_id = :org AND e.entry_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                GROUP BY l.account_id""",
                new MapSqlParameterSource("org", organizationId).addValue("from", from).addValue("to", to),
                (row, n) -> new Totals(row.getLong("account_id"), row.getBigDecimal("debits"),
                        row.getBigDecimal("credits")));
    }

    /** One account's totals before a date (for the opening balance of a period). */
    Totals totalsBefore(Long organizationId, Long accountId, LocalDate before) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(l.debit), 0) AS debits, COALESCE(SUM(l.credit), 0) AS credits
                FROM journal_lines l JOIN journal_entries e ON e.id = l.journal_entry_id
                WHERE l.organization_id = :org AND l.account_id = :account AND e.entry_date < CAST(:before AS date)""",
                new MapSqlParameterSource("org", organizationId).addValue("account", accountId)
                        .addValue("before", before),
                (row, n) -> new Totals(accountId, row.getBigDecimal("debits"), row.getBigDecimal("credits")));
    }

    /** One account's lines in a period, oldest first (balance filled in by the service). */
    List<LedgerLine> lines(Long organizationId, Long accountId, LocalDate from, LocalDate to) {
        return jdbc.query("""
                SELECT e.id, e.entry_date, e.kind, e.source_id, e.description,
                       EXISTS (SELECT 1 FROM journal_entries r WHERE r.reverses_entry_id = e.id) AS reversed,
                       l.debit, l.credit
                FROM journal_lines l JOIN journal_entries e ON e.id = l.journal_entry_id
                WHERE l.organization_id = :org AND l.account_id = :account
                  AND e.entry_date BETWEEN CAST(:from AS date) AND CAST(:to AS date)
                ORDER BY e.entry_date, e.id, l.line_number""",
                new MapSqlParameterSource("org", organizationId).addValue("account", accountId)
                        .addValue("from", from).addValue("to", to),
                (row, n) -> new LedgerLine(row.getLong("id"), row.getObject("entry_date", LocalDate.class),
                        EntryKind.valueOf(row.getString("kind")), row.getObject("source_id", Long.class),
                        row.getString("description"), row.getBoolean("reversed"), row.getBigDecimal("debit"),
                        row.getBigDecimal("credit"), null));
    }
}
