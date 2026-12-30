/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.workflow.execution.web.rest;

import static com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder.byteChef;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.security.web.authentication.CredentialType;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException;
import com.bytechef.platform.workflow.execution.exception.ApprovalFormAccessException.Reason;
import com.bytechef.platform.workflow.execution.facade.ApprovalFormFacade;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.web.rest.model.ApprovalFormModel;
import com.bytechef.tenant.TenantContext;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.saml2.provider.service.authentication.DefaultSaml2AuthenticatedPrincipal;
import org.springframework.security.saml2.provider.service.authentication.Saml2AssertionAuthentication;
import org.springframework.security.saml2.provider.service.authentication.Saml2ResponseAssertion;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * @author Ivica Cardic
 */
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = {
    ApprovalFormApiController.class,
    ApprovalFormApiControllerIntTest.ApprovalFormApiControllerIntTestConfiguration.class,
    GlobalResponseEntityExceptionHandler.class
})
@WebMvcTest(controllers = ApprovalFormApiController.class, properties = "bytechef.coordinator.enabled=true")
class ApprovalFormApiControllerIntTest {

    private static final String ADMIN = "admin@localhost.com";
    private static final String APPROVAL_FORM_PATH = "/internal/approval-form/{id}";
    private static final String RESPONSES_PATH = "/internal/approval-form/{id}/responses";
    private static final String TOKEN = "v1.1792298229.payload.signature";

    @MockitoBean
    private ApprovalFormFacade approvalFormFacade;

    @MockitoBean
    private JobResumeFacade jobResumeFacade;

    @Autowired
    private MockMvc mockMvc;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testGetApprovalFormReturnsTheForm() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(
            Optional.of(Map.of("formTitle", "Approve the invoice")));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formTitle").value("Approve the invoice"));
    }

    @Test
    void testQuestionFormHasItsKind() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(
            Optional.of(Map.of("formTitle", "Which region?", "requestKind", "QUESTION")));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.requestKind").value("QUESTION"));
    }

    @Test
    void testApprovalFormHasNoKind() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(
            Optional.of(Map.of("formTitle", "Approve the invoice")));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.requestKind").doesNotExist());
    }

    @Test
    void testGetApprovalFormIsNotFoundWhenTheApprovalIsNoLongerPending() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(Optional.empty());

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isNotFound());
    }

    @Test
    void testGetApprovalFormIsConflictWhenTheRunHasNotPausedForTheApproval() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(Optional.empty());
        when(approvalFormFacade.isNotYetPaused(TOKEN, null)).thenReturn(true);

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isConflict());
    }

    @Test
    void testQueuedRestrictedFormSignedOutIs401() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(Optional.empty());
        when(approvalFormFacade.isNotYetPaused(TOKEN, null))
            .thenThrow(new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.title").value("Sign-in required"));
    }

    @Test
    void testQueuedRestrictedFormWrongUserIs403() throws Exception {
        signIn("user@localhost.com", "user@localhost.com");

        when(approvalFormFacade.fetchApprovalForm(TOKEN, "user@localhost.com")).thenReturn(Optional.empty());
        when(approvalFormFacade.isNotYetPaused(TOKEN, "user@localhost.com")).thenThrow(
            new ApprovalFormAccessException(Reason.FORBIDDEN));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value(JobResumeFacade.NOT_ALLOWED_TEXT));
    }

    @Test
    void testGetApprovalFormIsBadRequestForAnInvalidToken() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new IllegalArgumentException("Invalid approval form id"));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isBadRequest());
    }

    @Test
    void testGetApprovalFormIsServerErrorWhenLoadingTheFormFails() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new RuntimeException(
                new IllegalStateException("cannot execute SELECT FOR UPDATE in a read-only transaction")));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isInternalServerError());
    }

    @Test
    void testRestrictedFormSignedOutIs401() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Sign-in required"))
            .andExpect(jsonPath("$.detail").value("Sign in to see and answer this request."))
            .andExpect(jsonPath("$.formTitle").doesNotExist())
            .andExpect(jsonPath("$.inputs").doesNotExist());
    }

    @Test
    void testRestrictedFormWrongUserIs403() throws Exception {
        signIn("user@localhost.com", "user@localhost.com");

        when(approvalFormFacade.fetchApprovalForm(TOKEN, "user@localhost.com")).thenThrow(
            new ApprovalFormAccessException(Reason.FORBIDDEN));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Not allowed"))
            .andExpect(jsonPath("$.detail").value(JobResumeFacade.NOT_ALLOWED_TEXT))
            .andExpect(jsonPath("$.formTitle").doesNotExist())
            .andExpect(jsonPath("$.inputs").doesNotExist());
    }

    @Test
    void testRestrictedFormListedUserSeesIt() throws Exception {
        signIn(ADMIN, ADMIN);

        when(approvalFormFacade.fetchApprovalForm(TOKEN, ADMIN)).thenReturn(
            Optional.of(Map.of("formTitle", "Which region?", "respondentsRestricted", true)));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formTitle").value("Which region?"))
            .andExpect(jsonPath("$.respondentsRestricted").value(true));
    }

    @Test
    void testOpenFormStaysPublic() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenReturn(
            Optional.of(Map.of("formTitle", "Which region?", "respondentsRestricted", false)));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formTitle").value("Which region?"))
            .andExpect(jsonPath("$.respondentsRestricted").value(false));
    }

    @Test
    void testListedUserAnswers() throws Exception {
        signIn(ADMIN, ADMIN);

        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN)))
            .thenReturn(JobResumeOutcome.OK);

        performAnswer()
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        verify(jobResumeFacade).resumeRestrictedJob(
            TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN));
        verifyNoMoreInteractions(jobResumeFacade);
    }

    @Test
    void testTheListIsComparedWithTheEmailOfTheAccountNotWithItsLogin() throws Exception {
        signIn(ADMIN, "mallory@example.com");

        when(approvalFormFacade.fetchApprovalForm(TOKEN, "mallory@example.com")).thenThrow(
            new ApprovalFormAccessException(Reason.FORBIDDEN));
        when(
            jobResumeFacade.resumeRestrictedJob(
                TOKEN, Map.of("question_0", "option_1"), byteChef("mallory@example.com", ADMIN)))
                    .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isForbidden());

        performAnswer().andExpect(status().isForbidden());
    }

    @Test
    void testSignedInAccountWithoutAnEmailIsRefused() throws Exception {
        setAuthentication(UsernamePasswordAuthenticationToken.authenticated(userDetails(ADMIN), null, List.of()));

        when(approvalFormFacade.fetchApprovalForm(TOKEN, "")).thenThrow(
            new ApprovalFormAccessException(Reason.FORBIDDEN));
        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef("", ADMIN)))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isForbidden());

        performAnswer().andExpect(status().isForbidden());
    }

    @Test
    void testDeactivatedAccountDoesNotSeeARestrictedForm() throws Exception {
        signIn(ADMIN, ADMIN, false);

        when(approvalFormFacade.fetchApprovalForm(TOKEN, ADMIN)).thenReturn(
            Optional.of(Map.of("formTitle", "Which region?", "respondentsRestricted", true)));
        when(approvalFormFacade.fetchApprovalForm(TOKEN, "")).thenThrow(
            new ApprovalFormAccessException(Reason.FORBIDDEN));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.title").value("Not allowed"))
            .andExpect(jsonPath("$.formTitle").doesNotExist());
    }

    @Test
    void testDeactivatedAccountDoesNotAnswer() throws Exception {
        signIn(ADMIN, ADMIN, false);

        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN)))
            .thenReturn(JobResumeOutcome.OK);
        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef("", ADMIN)))
            .thenReturn(JobResumeOutcome.NOT_ALLOWED);

        performAnswer()
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.title").value("Not allowed"));
    }

    @Test
    void testRememberedAccountAnswers() throws Exception {
        signIn(ADMIN, ADMIN);

        setAuthentication(new RememberMeAuthenticationToken("key", userDetails(ADMIN), List.of()));

        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN)))
            .thenReturn(JobResumeOutcome.OK);

        performAnswer().andExpect(status().isNoContent());
    }

    @Test
    void testSocialSignInAccountSeesAndAnswers() throws Exception {
        when(approvalFormFacade.fetchAccountEmail(ADMIN)).thenReturn(Optional.of(ADMIN));
        when(approvalFormFacade.fetchApprovalForm(TOKEN, ADMIN)).thenReturn(
            Optional.of(Map.of("formTitle", "Which region?", "respondentsRestricted", true)));
        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN)))
            .thenReturn(JobResumeOutcome.OK);

        setAuthentication(
            new OAuth2AuthenticationToken(
                new DefaultOAuth2User(
                    List.of(new SimpleGrantedAuthority("ROLE_USER")), Map.of("login", ADMIN), "login"),
                List.of(new SimpleGrantedAuthority("ROLE_USER")), "github"));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formTitle").value("Which region?"));

        performAnswer().andExpect(status().isNoContent());

        verify(jobResumeFacade).resumeRestrictedJob(
            TOKEN, Map.of("question_0", "option_1"), byteChef(ADMIN, ADMIN));
    }

    @Test
    void testApiKeyIsSignedOut() throws Exception {
        when(approvalFormFacade.fetchAccountEmail(ADMIN)).thenReturn(Optional.of(ADMIN));
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        setAuthentication(new TestApiKeyAuthenticationToken());

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isUnauthorized());

        performAnswer().andExpect(status().isUnauthorized());

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testSamlSessionIsSignedOut() throws Exception {
        when(approvalFormFacade.fetchAccountEmail(ADMIN)).thenReturn(Optional.of(ADMIN));
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        setAuthentication(samlAuthentication());

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isUnauthorized());

        performAnswer()
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.title").value("Sign-in required"));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testAnonymousIsSignedOut() throws Exception {
        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        setAuthentication(
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
            .andExpect(status().isUnauthorized());

        performAnswer().andExpect(status().isUnauthorized());

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testSignedOutPostIs401() throws Exception {
        performAnswer()
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Sign-in required"));

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testIdentityThatIsNotASignedInAccountIsSignedOut() throws Exception {
        signIn(ADMIN, ADMIN);

        when(approvalFormFacade.fetchApprovalForm(TOKEN, null)).thenThrow(
            new ApprovalFormAccessException(Reason.UNAUTHORIZED));

        for (Authentication authentication : List.of(
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))),
            UsernamePasswordAuthenticationToken.unauthenticated(userDetails(ADMIN), null),
            new OtherAuthenticationToken(userDetails(ADMIN), true),
            new OtherAuthenticationToken(userDetails(ADMIN), false))) {

            setAuthentication(authentication);

            mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
                .andExpect(status().isUnauthorized());

            performAnswer().andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(jobResumeFacade);
    }

    @Test
    void testWrongUserPostIs403AndTheQuestionStaysOpen() throws Exception {
        signIn("user@localhost.com", "user@localhost.com");

        stubOutcome(JobResumeOutcome.NOT_ALLOWED);

        performAnswer()
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Not allowed"))
            .andExpect(jsonPath("$.detail").value(JobResumeFacade.NOT_ALLOWED_TEXT));
    }

    @Test
    void testOtherTenantSessionIsRefused() throws Exception {
        signIn(ADMIN, ADMIN);

        when(approvalFormFacade.fetchApprovalForm(TOKEN, ADMIN)).thenAnswer(invocation -> {
            if (Objects.equals(TenantContext.getCurrentTenantId(), "000042")) {
                throw new ApprovalFormAccessException(Reason.FORBIDDEN);
            }

            return Optional.of(Map.of("formTitle", "Which region?", "respondentsRestricted", true));
        });
        when(jobResumeFacade.resumeRestrictedJob(any(), any(), any())).thenAnswer(
            invocation -> Objects.equals(TenantContext.getCurrentTenantId(), "000042")
                ? JobResumeOutcome.NOT_ALLOWED : JobResumeOutcome.OK);

        TenantContext.runWithTenantId("000042", () -> {
            mockMvc.perform(get(APPROVAL_FORM_PATH, TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.formTitle").doesNotExist());

            performAnswer().andExpect(status().isForbidden());
        });
    }

    @Test
    void testRuleApprovalStillNeedsItsReviewer() throws Exception {
        signIn(ADMIN, ADMIN);

        stubOutcome(JobResumeOutcome.REVIEWER_REQUIRED);

        performAnswer()
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Approver required"))
            .andExpect(jsonPath("$.detail").value(JobResumeFacade.REVIEWER_REQUIRED_TEXT));
    }

    @Test
    void testApprovedOnAQuestionIsRefused() throws Exception {
        signIn(ADMIN, ADMIN);

        when(jobResumeFacade.resumeRestrictedJob(TOKEN, Map.of("approved", true), byteChef(ADMIN, ADMIN)))
            .thenThrow(new ApprovalInputException(List.of("Answer at least one question.")));

        mockMvc.perform(
            post(RESPONSES_PATH, TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\": true}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errors[0]").value("Answer at least one question."));
    }

    @ParameterizedTest
    @CsvSource({
        "INVALID_ID, 400", "NOT_YET_SUSPENDED, 409", "GONE, 410", "JOB_FAILED, 422"
    })
    void testOtherOutcomesKeepTheirStatus(JobResumeOutcome outcome, int status) throws Exception {
        signIn(ADMIN, ADMIN);

        stubOutcome(outcome);

        performAnswer()
            .andExpect(status().is(status))
            .andExpect(content().string(""));
    }

    @Test
    void testAnswerThatLostTheRaceIsGone() throws Exception {
        signIn(ADMIN, ADMIN);

        when(jobResumeFacade.resumeRestrictedJob(any(), any(), any())).thenThrow(
            new RuntimeException(new OptimisticLockingFailureException("stale")));

        performAnswer().andExpect(status().isGone());
    }

    @Test
    void testUnexpectedFailureTellsNothingAboutTheRequest() throws Exception {
        signIn(ADMIN, ADMIN);

        when(jobResumeFacade.resumeRestrictedJob(any(), any(), any())).thenThrow(
            new RuntimeException(new IllegalStateException("secret question")));

        performAnswer()
            .andExpect(status().isInternalServerError())
            .andExpect(content().string(not(containsString("secret"))));
    }

    private ResultActions performAnswer() throws Exception {
        return mockMvc.perform(
            post(RESPONSES_PATH, TOKEN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"question_0\": \"option_1\"}"));
    }

    @SuppressWarnings("deprecation")
    private static Authentication samlAuthentication() {
        Saml2ResponseAssertion saml2ResponseAssertion = Saml2ResponseAssertion.withResponseValue("<saml2:Response/>")
            .nameId(ADMIN)
            .attributes(Map.of("email", List.of(ADMIN)))
            .build();

        return new Saml2AssertionAuthentication(
            new DefaultSaml2AuthenticatedPrincipal(ADMIN, saml2ResponseAssertion), saml2ResponseAssertion,
            List.of(new SimpleGrantedAuthority("ROLE_USER")), "saml-1");
    }

    private static void setAuthentication(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private void signIn(String login, String email) {
        signIn(login, email, true);
    }

    private void signIn(String login, String email, boolean activated) {
        when(approvalFormFacade.fetchAccountEmail(login)).thenReturn(
            activated ? Optional.of(email) : Optional.empty());

        setAuthentication(UsernamePasswordAuthenticationToken.authenticated(userDetails(login), null, List.of()));
    }

    private void stubOutcome(JobResumeOutcome outcome) {
        when(jobResumeFacade.resumeRestrictedJob(any(), any(), any())).thenReturn(outcome);
    }

    private static UserDetails userDetails(String login) {
        return new User(login, "password", List.of());
    }

    @TestConfiguration
    static class ApprovalFormApiControllerIntTestConfiguration {

        @Bean
        ConversionService conversionService() {
            GenericConversionService conversionService = new GenericConversionService();

            conversionService.addConverter(
                Map.class, ApprovalFormModel.class,
                approvalForm -> new ApprovalFormModel()
                    .formTitle((String) approvalForm.get("formTitle"))
                    .requestKind((String) approvalForm.get("requestKind"))
                    .respondentsRestricted((Boolean) approvalForm.get("respondentsRestricted")));

            return conversionService;
        }
    }

    private static final class TestApiKeyAuthenticationToken extends AbstractApiKeyAuthenticationToken {

        private TestApiKeyAuthenticationToken() {
            super(1L, new User(ADMIN, "", List.of(new SimpleGrantedAuthority("ROLE_USER"))), 1L);
        }

        @Override
        public CredentialType getCredentialType() {
            return CredentialType.AUTOMATION_API_KEY;
        }

        @Override
        public PlatformType getPlatformType() {
            return PlatformType.AUTOMATION;
        }
    }

    private static final class OtherAuthenticationToken extends AbstractAuthenticationToken {

        private final UserDetails userDetails;

        private OtherAuthenticationToken(UserDetails userDetails, boolean authenticated) {
            super(List.of());

            this.userDetails = userDetails;

            setAuthenticated(authenticated);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return userDetails;
        }
    }
}
