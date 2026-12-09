package com.gestionesteticaintegral.payments;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.identity.service.JwtService;
import com.gestionesteticaintegral.payments.controller.PaymentSettingsController;
import com.gestionesteticaintegral.payments.service.PaymentSettingsService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.config.SecurityConfig;
import com.gestionesteticaintegral.shared.exception.ConflictException;

@WebMvcTest(PaymentSettingsController.class)
@Import(SecurityConfig.class)
class PaymentSettingsControllerTest {
    private static final UUID SERVICE = UUID.randomUUID();
    private static final String URL = "/api/v1/admin/payment-settings";
    private static final String DATA = """
            {"transferEnabled":false,"cashEnabled":true,"mercadoPagoEnabled":false,
             "paymentHoldHours":12,"approvalHoldHours":24,"version":0,"accounts":[]}
            """;
    @Autowired MockMvc mvc;
    @MockitoBean PaymentSettingsService conditions;
    @MockitoBean JwtService jwt;
    @MockitoBean UserRepository users;

    private void session(Role role, boolean delegated) {
        UUID id = UUID.randomUUID();
        var user = role == Role.CUSTOMER ? User.registerCustomer("customer@example.test", null)
                : User.createAdministrativeUser("staff@example.test", null, role);
        ReflectionTestUtils.setField(user, "id", id);
        if (delegated) user.setPermissions(java.util.Set.of(User.Permission.MANAGE_SERVICES));
        when(jwt.validateToken("token")).thenReturn(new JwtService.AuthenticatedUser(id, role));
        when(users.findById(id)).thenReturn(Optional.of(user));
    }
    @Test void anonymousCannotReadConfiguration() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        verifyNoInteractions(conditions);
    }
    @Test void customerCannotReadOrWriteConfiguration() throws Exception {
        session(Role.CUSTOMER, false);
        mvc.perform(get(URL).header("Authorization", "Bearer token")).andExpect(status().isForbidden());
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isForbidden());
        verifyNoInteractions(conditions);
    }
    @Test void catalogPermissionDoesNotGrantAccessToPaymentConfiguration() throws Exception {
        session(Role.COLLABORATOR, true);
        mvc.perform(get(URL).header("Authorization", "Bearer token")).andExpect(status().isForbidden());
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isForbidden());
        verifyNoInteractions(conditions);
    }
    @Test void adminCanConfigureGlobalPolicy() throws Exception {
        session(Role.ADMIN, false);
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isOk());
        verify(conditions).update(argThat(request -> request.paymentHoldHours().intValueExact() == 12));
    }
    @Test void invalidOrFractionalHoursDoNotReachUseCase() throws Exception {
        session(Role.ADMIN, false);
        for (String value : new String[]{"0", "-1", "1.5", "2147483648"}) {
            mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON)
                    .content(DATA.replace("\"paymentHoldHours\":12", "\"paymentHoldHours\":" + value)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("errors.paymentHoldHours").exists());
        }
        verifyNoInteractions(conditions);
    }
    @Test void staleUpdateReturnsConflict() throws Exception {
        session(Role.ADMIN, false);
        when(conditions.update(any())).thenThrow(new ConflictException("PAYMENT_SETTINGS_CHANGED", "Recargar"));
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isConflict()).andExpect(jsonPath("code").value("PAYMENT_SETTINGS_CHANGED"));
    }
}
