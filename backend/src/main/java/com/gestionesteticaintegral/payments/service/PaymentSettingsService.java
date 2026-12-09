package com.gestionesteticaintegral.payments.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.payments.service.MercadoPagoOrdersClient;
import com.gestionesteticaintegral.payments.dto.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentSettingsService {
    private final PaymentSettingsRepository settings;
    private final BankTransferSettingsRepository banks;
    private final MercadoPagoOrdersClient mercadoPago;
    private final AuditLogRepository auditLogs;
    private final UserRepository users;
    private final java.time.Clock agendaClock;

    public PaymentSettings current() {
        return settings.findById("MAIN").orElseThrow(() -> new IllegalStateException("Falta la configuración global de pagos"));
    }

    /** Serialize policy and account changes with booking snapshots. */
    public PaymentSettings lockCurrent() { return settings.lockCurrent().orElseThrow(); }

    public List<BankTransferSettings> accounts() {
        return banks.findAll().stream().sorted(Comparator
                .comparing((BankTransferSettings account) -> !"MAIN".equals(account.getId()))
                .thenComparing(BankTransferSettings::getId)).toList();
    }

    public PaymentSettingsResponse get() { return response(current()); }

    @Transactional
    public PaymentSettingsResponse update(PaymentSettingsRequest request) {
        var policy = lockCurrent();
        String previous = policy.snapshot();
        if (policy.getVersion() != request.version())
            throw new ConflictException("PAYMENT_SETTINGS_CHANGED", "La configuración cambió. Recargá antes de guardar");
        if (request.transferEnabled() && request.accounts().isEmpty())
            throw new BusinessRuleException("BANK_TRANSFER_UNAVAILABLE", "Agregá una cuenta bancaria para habilitar transferencias");
        if (request.mercadoPagoEnabled() && !mercadoPago.isConfigured())
            throw new BusinessRuleException("MERCADO_PAGO_NOT_CONFIGURED", "Mercado Pago no está configurado");
        var accounts = new ArrayList<BankTransferSettings>();
        try {
            for (int i = 0; i < request.accounts().size(); i++) {
                var input = request.accounts().get(i);
                String id = i == 0 ? "MAIN" : "ACCOUNT_" + i;
                var account = banks.findById(id).orElseGet(() -> BankTransferSettings.forAccount(id));
                account.update(input.bankName(), input.accountHolder(), input.accountType(), input.accountNumber(),
                        input.currency(), input.instructions());
                if (!"UYU".equalsIgnoreCase(account.getCurrency()))
                    throw new IllegalArgumentException("Las cuentas deben recibir pagos en UYU");
                accounts.add(account);
            }
            policy.update(request.transferEnabled(), request.cashEnabled(), request.mercadoPagoEnabled(),
                    request.paymentHoldHours().intValueExact(), request.approvalHoldHours().intValueExact());
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException("INVALID_PAYMENT_SETTINGS", exception.getMessage());
        }
        var retainedIds = accounts.stream().map(BankTransferSettings::getId).toList();
        banks.deleteAll(banks.findAll().stream().filter(account -> !retainedIds.contains(account.getId())).toList());
        banks.saveAllAndFlush(accounts);
        settings.flush();
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        User actor = authentication != null && authentication.getPrincipal() instanceof UUID id
                ? users.findById(id).orElse(null) : null;
        auditLogs.save(new AuditLog(actor, "PaymentSettings:UPDATE",
                UUID.nameUUIDFromBytes("payment-settings:MAIN".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                previous, policy.snapshot() + ";accounts=" + accounts.size(), agendaClock.instant()));
        return response(policy);
    }

    private PaymentSettingsResponse response(PaymentSettings policy) {
        return new PaymentSettingsResponse(policy.isTransferEnabled(), policy.isCashEnabled(), policy.isMercadoPagoEnabled(),
                mercadoPago.isConfigured(), policy.getPaymentHoldHours(), policy.getApprovalHoldHours(), policy.getVersion(),
                accounts().stream().map(BankTransferSettingsDetails::from).toList());
    }
}
