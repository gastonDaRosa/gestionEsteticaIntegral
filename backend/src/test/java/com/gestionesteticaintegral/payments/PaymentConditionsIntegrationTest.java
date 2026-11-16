package com.gestionesteticaintegral.payments;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import com.gestionesteticaintegral.TestcontainersConfiguration;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.payments.service.HttpMercadoPagoOrdersClient;
import com.gestionesteticaintegral.repository.*;

@SpringBootTest(properties = "app.integrations.mercado-pago.access-token=synthetic-test-token")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PaymentConditionsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired TreatmentServiceRepository services;
    @Autowired UserRepository users;
    @Autowired JwtService jwt;
    @Autowired com.gestionesteticaintegral.payments.service.PaymentSettingsService globalPayments;
    @Autowired PaymentSettingsRepository paymentSettings;
    @Autowired org.springframework.transaction.support.TransactionTemplate transactions;
    @Autowired com.gestionesteticaintegral.payments.service.BankTransferSettingsService bankSettings;
    @MockitoSpyBean PaymentConditionsRevisionRepository revisions;
    @MockitoSpyBean HttpMercadoPagoOrdersClient mercadoPago;
    @MockitoBean(name = "googleIdTokenDecoder") JwtDecoder googleDecoder;

    @BeforeEach void configureBank() {
        transactions.executeWithoutResult(status -> paymentSettings.lockCurrent().orElseThrow().update(true, true, false, 12, 24));
        bankSettings.update(new com.gestionesteticaintegral.payments.dto.BankTransferSettingsDetails(
                true, "Banco", "Titular", "Caja de ahorro", "12345", "UYU", ""));
    }

    @Test void globalSettingsPersistMultipleAccountsAndRejectStaleUpdates() throws Exception {
        var token = token(Role.ADMIN);
        String payload = """
                {"transferEnabled":true,"cashEnabled":true,"mercadoPagoEnabled":false,
                 "paymentHoldHours":6,"approvalHoldHours":30,"version":%d,"accounts":[
                 {"bankName":"Banco A","accountHolder":"Leniza","accountType":"CA","accountNumber":"111","currency":"UYU","instructions":""},
                 {"bankName":"Banco B","accountHolder":"Leniza","accountType":"CA","accountNumber":"222","currency":"UYU","instructions":""}]}
                """.formatted(globalPayments.get().version());
        mvc.perform(put("/api/v1/admin/payment-settings").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andDo(result -> { if (result.getResolvedException() != null) throw result.getResolvedException(); })
                .andExpect(status().isOk()).andExpect(jsonPath("accounts.length()").value(2))
                .andExpect(jsonPath("paymentHoldHours").value(6)).andExpect(jsonPath("approvalHoldHours").value(30));
        mvc.perform(get("/api/v1/admin/payment-settings").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("accounts[1].accountNumber").value("222"));
        // Account ordering uses stable IDs; account membership, not presentation order, is the contract.
        assertThat(globalPayments.get().accounts()).extracting(item -> item.accountNumber()).containsExactlyInAnyOrder("111", "222");
        mvc.perform(put("/api/v1/admin/payment-settings").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isConflict());
        // Editing a saved configuration updates account rows rather than losing them after a bulk delete.
        var saved = globalPayments.get();
        var edited = globalPayments.update(new com.gestionesteticaintegral.payments.dto.PaymentSettingsRequest(
                true, true, false, new BigDecimal("8"), new BigDecimal("24"), saved.version(), saved.accounts()));
        assertThat(edited.accounts()).hasSize(2);
        assertThat(edited.paymentHoldHours()).isEqualTo(8);
    }

    @Test void invalidGlobalUpdateDoesNotRemoveExistingAccounts() throws Exception {
        var token = token(Role.ADMIN);
        var before = globalPayments.get();
        String payload = """
                {"transferEnabled":true,"cashEnabled":false,"mercadoPagoEnabled":false,
                 "paymentHoldHours":12,"approvalHoldHours":24,"version":%d,"accounts":[]}
                """.formatted(before.version());
        mvc.perform(put("/api/v1/admin/payment-settings").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnprocessableEntity());
        assertThat(globalPayments.get().accounts()).isEqualTo(before.accounts());
    }

    private TreatmentService service() {
        return services.saveAndFlush(new TreatmentService("CU21", 60, new BigDecimal("1000"), new BigDecimal("200")));
    }
    private String token(Role role) {
        return jwt.generateToken(users.saveAndFlush(User.createAdministrativeUser(
                "cu21-" + UUID.randomUUID() + "@example.test", null, role)));
    }
    private String url(TreatmentService service) { return "/api/v1/admin/services/" + service.getId() + "/payment-conditions"; }
    private String body(long version, String value) {
        return body(version, value, false);
    }
    private String body(long version, String value, boolean mercadoPagoEnabled) {
        return """
                {"paymentMode":"DEPOSIT","depositType":"PERCENTAGE","depositValue":%s,
                 "transferEnabled":true,"cashEnabled":false,"mercadoPagoEnabled":%s,"version":%d}
                """.formatted(value, mercadoPagoEnabled, version);
    }

    @Test void storesPolicyAndAuditAndRejectsAStaleVersion() throws Exception {
        var service = service(); var token = token(Role.ADMIN);
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "25")))
                .andExpect(status().isOk()).andExpect(jsonPath("requiredAmount").value(250));

        var reloaded = services.findById(service.getId()).orElseThrow();
        assertThat(reloaded.getCurrentDeposit()).isEqualByComparingTo("250");
        assertThat(revisions.findByServiceIdOrderByChangedAtDescIdDesc(service.getId()))
                .singleElement().satisfies(item -> {
                    assertThat(item.getChangedBy()).isNotNull();
                    assertThat(item.getChangedAt()).isNotNull();
                    assertThat(item.getSnapshot()).contains("PERCENTAGE", "25");
                });
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "30")))
                .andExpect(status().isConflict());
        assertThat(services.findById(service.getId()).orElseThrow().getCurrentDeposit()).isEqualByComparingTo("250");
    }

    @Test void serviceUpdateOnlyChangesDepositAndReportsGlobalMethods() throws Exception {
        var service = service();
        var token = token(Role.ADMIN);
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "25", true)))
                .andExpect(status().isOk()).andExpect(jsonPath("requiredAmount").value(250))
                .andExpect(jsonPath("mercadoPagoEnabled").value(false));
        assertThat(services.findById(service.getId()).orElseThrow().getPaymentConditions().isMercadoPagoEnabled()).isFalse();
    }
    @Test void rollbackIncludesPolicyWhenAuditWriteFails() throws Exception {
        var service = service();
        doThrow(new org.springframework.dao.DataIntegrityViolationException("forced audit failure"))
                .when(revisions).saveAndFlush(any(PaymentConditionsRevision.class));
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token(Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "25")))
                .andExpect(status().isInternalServerError());
        assertThat(services.findById(service.getId()).orElseThrow().getCurrentDeposit()).isEqualByComparingTo("200");
    }
    @Test void rejectsInvalidValuesAndInactiveServicesWithoutWritingHistory() throws Exception {
        var service = service(); var token = token(Role.ADMIN);
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "101")))
                .andExpect(status().isUnprocessableEntity());
        service.deactivate(); service = services.saveAndFlush(service);
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "25")))
                .andExpect(status().isUnprocessableEntity());
        assertThat(revisions.findByServiceIdOrderByChangedAtDescIdDesc(service.getId())).isEmpty();
    }
    @Test void configurationReadAndWriteAreRestrictedToAdmin() throws Exception {
        var service = service();
        mvc.perform(get(url(service))).andExpect(status().isUnauthorized());
        var token = token(Role.COLLABORATOR);
        mvc.perform(get(url(service)).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        mvc.perform(put(url(service)).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(service.getVersion(), "25")))
                .andExpect(status().isForbidden());
    }
}
