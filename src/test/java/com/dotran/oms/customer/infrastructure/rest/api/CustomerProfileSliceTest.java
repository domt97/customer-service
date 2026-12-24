package com.dotran.oms.customer.infrastructure.rest.api;

import com.dotran.oms.core.domain.id.CustomerId;
import com.dotran.oms.core.logging.MdcProperties;
import com.dotran.oms.core.rest.logging.RequestLoggingProperties;
import com.dotran.oms.customer.application.command.DeleteProfileCmd;
import com.dotran.oms.customer.application.command.SaveProfileCmd;
import com.dotran.oms.customer.application.dto.SavedProfile;
import com.dotran.oms.customer.application.exception.ProfileChangedException;
import com.dotran.oms.customer.application.exception.ProfileNotFoundException;
import com.dotran.oms.customer.application.exception.SignedInUserChangedException;
import com.dotran.oms.customer.application.usecase.DeleteProfileUseCase;
import com.dotran.oms.customer.application.usecase.GetProfileUseCase;
import com.dotran.oms.customer.application.usecase.SaveProfileUseCase;
import com.dotran.oms.customer.domain.model.CustomerName;
import com.dotran.oms.customer.domain.model.CustomerProfile;
import com.dotran.oms.customer.domain.model.PhoneNumber;
import com.dotran.oms.customer.domain.model.ProfileRevision;
import com.dotran.oms.customer.infrastructure.config.JacksonConfig;
import com.dotran.oms.customer.infrastructure.security.SecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.TransactionTimedOutException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The contract of oms-workspace {@code integration.md}: each answer, its code, and their order. */
@WebMvcTest(controllers = CustomerProfileController.class, properties = {
        "oms.security.issuer-uri=http://idp.invalid/realms/oms",
        "oms.security.jwk-set-uri=http://idp.invalid/realms/oms/certs"
})
@Import({SecurityConfig.class, JacksonConfig.class, MdcProperties.class, RequestLoggingProperties.class})
@DisplayName("/v1/customer/me")
class CustomerProfileSliceTest {

    private static final String ME = "/v1/customer/me";
    private static final String EXPECTED = "X-Expected-User";
    private static final CustomerId LAN = CustomerId.newCustomerId();
    private static final String LAN_ID = LAN.getValue().toString();
    private static final CustomerProfile PROFILE = CustomerProfile.create(LAN, new CustomerName(" Lan "),
            new PhoneNumber("+84901234567"));
    private static final String BODY = "{\"name\":\" Lan \",\"phone\":\"+84901234567\"}";

    @Autowired
    private MockMvc mvc;
    @MockBean
    private GetProfileUseCase getProfile;
    @MockBean
    private SaveProfileUseCase saveProfile;
    @MockBean
    private DeleteProfileUseCase deleteProfile;

    private static RequestPostProcessor token(String sub) {
        return jwt().jwt(token -> token.subject(sub).audience(List.of("oms-api")));
    }

    private static MockHttpServletRequestBuilder save(String body) {
        return put(ME).with(token(LAN_ID)).header(EXPECTED, LAN_ID).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultActions invalid(MockHttpServletRequestBuilder request, int errors) throws Exception {
        ResultActions result = mvc.perform(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED")).andExpect(jsonPath("$.errors", hasSize(errors)));
        verifyNoInteractions(saveProfile, deleteProfile);
        return result;
    }

    @Test
    @DisplayName("GET: the profile, never cached; 404 without one")
    void read() throws Exception {
        when(getProfile.get(LAN)).thenReturn(PROFILE);
        mvc.perform(get(ME).with(token(LAN_ID))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"customerId\":\"" + LAN_ID + "\",\"name\":\" Lan \","
                        + "\"phone\":\"+84901234567\",\"revision\":\"" + PROFILE.revision().value() + "\"}", true));

        when(getProfile.get(LAN)).thenThrow(new ProfileNotFoundException());
        mvc.perform(get(ME).with(token(LAN_ID))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_PROFILE_NOT_FOUND"));
    }

    @Test
    @DisplayName("PUT: 201 created, 200 changed; the values reach the use case untouched")
    void saved() throws Exception {
        when(saveProfile.save(any())).thenReturn(new SavedProfile(PROFILE, true));
        mvc.perform(save(BODY)).andExpect(status().isCreated()).andExpect(jsonPath("$.name").value(" Lan "));
        verify(saveProfile).save(new SaveProfileCmd(LAN, LAN, PROFILE.name(), PROFILE.phone(), null));

        when(saveProfile.save(any())).thenReturn(new SavedProfile(PROFILE, false));
        mvc.perform(save("{\"name\":\" Lan \",\"phone\":\"+84901234567\",\"revision\":\"old?\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(PROFILE.revision().value()));
        verify(saveProfile).save(new SaveProfileCmd(LAN, LAN, PROFILE.name(), PROFILE.phone(), new ProfileRevision("old?")));
    }

    @Test
    @DisplayName("DELETE: 204")
    void deleted() throws Exception {
        mvc.perform(delete(ME).with(token(LAN_ID)).header(EXPECTED, LAN_ID.toUpperCase()))
                .andExpect(status().isNoContent());
        verify(deleteProfile).delete(new DeleteProfileCmd(LAN, LAN));
    }

    @Test
    @DisplayName("the refusals of the use cases: 404 and 409 with their codes")
    void refusals() throws Exception {
        when(saveProfile.save(any())).thenThrow(new ProfileNotFoundException(), new ProfileChangedException(),
                new SignedInUserChangedException());
        mvc.perform(save(BODY)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_PROFILE_NOT_FOUND"));
        mvc.perform(save(BODY)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PROFILE_CHANGED"));
        mvc.perform(save(BODY)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SIGNED_IN_USER_CHANGED"));
        doThrow(new SignedInUserChangedException()).when(deleteProfile).delete(any());
        mvc.perform(delete(ME).with(token(LAN_ID)).header(EXPECTED, UUID.randomUUID())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SIGNED_IN_USER_CHANGED"));
    }

    @Test
    @DisplayName("401 without a token; 403 when its sub is not a UUID, before a broken body or a missing header")
    void whoIsAsking() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(get(ME), delete(ME),
                put(ME).contentType(MediaType.APPLICATION_JSON).content("{"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
        }
        for (String sub : List.of("lan", "1-1-1-1-1", LAN_ID + "0")) {
            for (MockHttpServletRequestBuilder request : List.of(get(ME), delete(ME),
                    put(ME).contentType(MediaType.APPLICATION_JSON).content("{"))) {
                mvc.perform(request.with(token(sub))).andExpect(status().isForbidden())
                        .andExpect(jsonPath("$.code").value("FORBIDDEN"));
            }
        }
        verifyNoInteractions(getProfile, saveProfile, deleteProfile);
    }

    @Test
    @DisplayName("415 and 413 come before the token")
    void guard() throws Exception {
        mvc.perform(put(ME).contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
        mvc.perform(put(ME).contentType(MediaType.APPLICATION_JSON).content("x".repeat(4097)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    @DisplayName("every wrong value is reported at once and never repeated")
    void allErrors() throws Exception {
        invalid(put(ME).with(token(LAN_ID)).header(EXPECTED, "Minh-Header").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"  \",\"phone\":\"0901999888\"}"), 3)
                .andExpect(content().string(not(containsString("0901999888"))))
                .andExpect(content().string(not(containsString("Minh-Header"))));
        invalid(put(ME).with(token(LAN_ID)).contentType(MediaType.APPLICATION_JSON).content(BODY), 1);
        invalid(delete(ME).with(token(LAN_ID)), 1);
        invalid(delete(ME).with(token(LAN_ID)).header(EXPECTED, "1-1-1-1-1"), 1);
        invalid(delete(ME).with(token(LAN_ID)).header(EXPECTED, LAN_ID, LAN_ID), 1);
        invalid(save("{}"), 2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "\"Zoe\"", "{\"name\":\"Zoe", "{\"name\":Zoe}",
            "{\"name\":5550001,\"phone\":\"+84901234567\"}", "{\"name\":true,\"phone\":\"+84901234567\"}",
            "{\"name\":\"Zoe\",\"phone\":84901234567}", "{\"name\":\"Zoe\",\"phone\":1.5}",
            "{\"name\":\"Zoe\",\"phone\":\"+84901234567\",\"revision\":5550001}",
            "{\"name\":\"Zoe\",\"phone\":\"+84901234567\",\"revision\":false}",
            "{\"name\":[\"Zoe\"],\"phone\":\"+84901234567\"}", "{\"name\":{\"a\":\"Zoe\"},\"phone\":\"+84901234567\"}"})
    @DisplayName("a body that is not the expected JSON is 400, never repeated")
    void malformed(String body) throws Exception {
        invalid(save(body), 1).andExpect(content().string(not(containsString("Zoe"))))
                .andExpect(content().string(not(containsString("5550001"))));
    }

    @Test
    @DisplayName("a busy database is 503 CUSTOMER_BUSY + Retry-After; another failure is a 500 without its message")
    void databaseFailures() throws Exception {
        when(saveProfile.save(any())).thenThrow(new TransactionTimedOutException("Lan"),
                new DataIntegrityViolationException("Failing row contains (Lan)"), new IllegalStateException("Lan"));
        mvc.perform(save(BODY)).andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "1"))
                .andExpect(jsonPath("$.code").value("CUSTOMER_BUSY"));
        for (int i = 0; i < 2; i++) {
            String answer = mvc.perform(save(BODY)).andExpect(status().isInternalServerError()).andReturn().getResponse()
                    .getContentAsString();
            assertThat(answer).doesNotContain("Lan");
        }
    }

    @Test
    @DisplayName("Accept: text/html changes nothing: each answer keeps its status, its code and its JSON body")
    void acceptIsIgnored() throws Exception {
        when(getProfile.get(LAN)).thenReturn(PROFILE);
        when(saveProfile.save(any())).thenThrow(new ProfileNotFoundException(), new ProfileChangedException(),
                new TransactionTimedOutException("Lan"), new IllegalStateException("Lan"));
        html(get(ME).with(token(LAN_ID)), 200, null);
        html(save("{\"name\":Zoe}"), 400, "VALIDATION_FAILED");
        html(save("{}"), 400, "VALIDATION_FAILED");
        html(get(ME).with(token("lan")), 403, "FORBIDDEN");
        html(save(BODY), 404, "CUSTOMER_PROFILE_NOT_FOUND");
        html(save(BODY), 409, "PROFILE_CHANGED");
        html(save(BODY), 503, "CUSTOMER_BUSY");
        html(save(BODY), 500, null);
        html(post(ME).with(token(LAN_ID)), 405, "METHOD_NOT_ALLOWED");
    }

    private void html(MockHttpServletRequestBuilder request, int status, String code) throws Exception {
        ResultActions answer = mvc.perform(request.accept(MediaType.TEXT_HTML)).andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        if (code != null) {
            answer.andExpect(jsonPath("$.code").value(code));
        }
    }

    @Test
    @DisplayName("signed in: an unknown path is 404 and a wrong method 405, not 500")
    void frameworkErrors() throws Exception {
        mvc.perform(get("/v1/customer/nope").with(token(LAN_ID))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(post(ME).with(token(LAN_ID))).andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow")).andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
