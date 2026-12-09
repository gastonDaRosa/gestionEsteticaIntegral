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
import com.gestionesteticaintegral.payments.controller.AdminPaymentConditionsController;
import com.gestionesteticaintegral.payments.service.PaymentConditionsService;
import com.gestionesteticaintegral.repository.UserRepository;
import com.gestionesteticaintegral.shared.config.SecurityConfig;
import com.gestionesteticaintegral.shared.exception.ConflictException;

@WebMvcTest(AdminPaymentConditionsController.class)
@Import(SecurityConfig.class)
class AdminPaymentConditionsControllerTest {
    private static final UUID SERVICE = UUID.randomUUID();
    private static final String URL = "/api/v1/admin/services/" + SERVICE + "/payment-conditions";
    private static final String DATA = """
            {"paymentMode":"DEPOSIT","depositType":"FIXED_AMOUNT","depositValue":0,
             "transferEnabled":false,"cashEnabled":false,"mercadoPagoEnabled":false,"version":0}
            """;
    @Autowired MockMvc mvc;
    @MockitoBean PaymentConditionsService conditions;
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
    @Test void adminCanConfigureZeroDeposit() throws Exception {
        session(Role.ADMIN, false);
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isOk());
        verify(conditions).update(eq(SERVICE), argThat(request -> request.depositValue().signum() == 0));
    }
    @Test void malformedAmountDoesNotReachUseCase() throws Exception {
        session(Role.ADMIN, false);
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON)
                .content(DATA.replace("\"depositValue\":0", "\"depositValue\":-1")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("errors.depositValue").exists());
        verifyNoInteractions(conditions);
    }
    @Test void staleUpdateReturnsConflict() throws Exception {
        session(Role.ADMIN, false);
        when(conditions.update(eq(SERVICE), any())).thenThrow(new ConflictException("PAYMENT_CONDITIONS_CHANGED", "Recargar"));
        mvc.perform(put(URL).header("Authorization", "Bearer token").contentType(MediaType.APPLICATION_JSON).content(DATA))
                .andExpect(status().isConflict()).andExpect(jsonPath("code").value("PAYMENT_CONDITIONS_CHANGED"));
    }
}
