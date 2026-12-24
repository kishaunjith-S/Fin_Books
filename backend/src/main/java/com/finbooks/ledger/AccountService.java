package com.finbooks.ledger;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finbooks.audit.AuditAction;
import com.finbooks.audit.AuditEntity;
import com.finbooks.audit.AuditLog;
import com.finbooks.common.exception.BadRequestException;
import com.finbooks.common.exception.ConflictException;
import com.finbooks.common.exception.ResourceNotFoundException;
import com.finbooks.ledger.AccountRequests.CreateAccountRequest;
import com.finbooks.ledger.AccountRequests.UpdateAccountRequest;
import com.finbooks.ledger.LedgerModels.AccountBalance;
import com.finbooks.organization.CurrentOrganizationProvider;
import com.finbooks.organization.OrganizationService;

/**
 * Accounts the organization adds itself: a loan, a second bank account, interest received.
 * The app's own accounts (system accounts like Sales, and each expense category's account)
 * cannot be edited or deactivated here: invoices, payments and expenses post to them.
 */
@Service
public class AccountService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final AccountRepository accountRepository;
    private final OrganizationService organizationService;
    private final CurrentOrganizationProvider currentOrganizationProvider;
    private final AuditLog auditLog;

    public AccountService(AccountRepository accountRepository, OrganizationService organizationService,
            CurrentOrganizationProvider currentOrganizationProvider, AuditLog auditLog) {
        this.accountRepository = accountRepository;
        this.organizationService = organizationService;
        this.currentOrganizationProvider = currentOrganizationProvider;
        this.auditLog = auditLog;
    }

    @Transactional
    public AccountBalance createAccount(CreateAccountRequest request) {
        String code = request.code().trim();
        checkCodeFree(code, null);
        Account account = accountRepository.saveAndFlush(Account.custom(
                organizationService.getCurrentOrganizationReference(), code, request.name().trim(), request.type()));
        auditLog.record(AuditAction.ACCOUNT_ADDED, AuditEntity.ACCOUNT, account.getId(),
                "Added account " + account.getCode() + " " + account.getName() + " (" + account.getType() + ")");
        return summary(account);
    }

    @Transactional
    public AccountBalance updateAccount(Long id, UpdateAccountRequest request) {
        Account account = editableAccount(id);
        String code = request.code().trim();
        checkCodeFree(code, account.getId());
        String before = account.getCode() + " " + account.getName();
        account.changeCode(code);
        account.rename(request.name().trim());
        accountRepository.flush();
        auditLog.record(AuditAction.ACCOUNT_UPDATED, AuditEntity.ACCOUNT, account.getId(),
                "Changed account " + before + " to " + account.getCode() + " " + account.getName());
        return summary(account);
    }

    /**
     * An inactive account cannot be used in new manual journals. Its lines and balance stay
     * in every report: deactivating hides nothing from the books.
     */
    @Transactional
    public void setActive(Long id, boolean active) {
        Account account = editableAccount(id);
        if (account.isActive() == active) {
            return;   // nothing changes, so nothing to log
        }
        account.setActive(active);
        auditLog.record(active ? AuditAction.ACCOUNT_REACTIVATED : AuditAction.ACCOUNT_DEACTIVATED, AuditEntity.ACCOUNT,
                account.getId(), (active ? "Reactivated" : "Deactivated") + " account " + account.getCode() + " "
                        + account.getName());
    }

    private Account editableAccount(Long id) {
        Account account = accountRepository.findByIdAndOrganizationId(id, organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Account", id));
        if (account.isManagedByApp()) {
            throw new BadRequestException(account.getExpenseCategoryId() != null
                    ? "This account belongs to an expense category: rename the category instead"
                    : account.getName() + " is used by the app itself and cannot be changed");
        }
        return account;
    }

    private void checkCodeFree(String code, Long exceptId) {
        accountRepository.findByOrganizationIdAndCode(organizationId(), code)
                .filter(other -> !other.getId().equals(exceptId))
                .ifPresent(other -> {
                    throw new ConflictException("Code " + code + " is already used by " + other.getName());
                });
    }

    private static AccountBalance summary(Account account) {
        return new AccountBalance(account.getId(), account.getCode(), account.getName(), account.getType(),
                account.getSystemKey(), account.getExpenseCategoryId(), account.isActive(), ZERO, ZERO, ZERO);
    }

    private Long organizationId() {
        return currentOrganizationProvider.getCurrentOrganizationId();
    }
}
