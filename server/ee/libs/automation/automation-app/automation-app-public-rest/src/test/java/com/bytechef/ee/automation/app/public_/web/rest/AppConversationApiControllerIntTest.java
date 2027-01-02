/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.chat.AppChatListener;
import com.bytechef.ee.automation.app.chat.AppChatRequestDecision;
import com.bytechef.ee.automation.app.domain.AppConversationEndReason;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppConversationMessageRole;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.dto.AppChatDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileContentDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileDTO;
import com.bytechef.ee.automation.app.dto.AppChatFileLimitsDTO;
import com.bytechef.ee.automation.app.dto.AppConversationDTO;
import com.bytechef.ee.automation.app.dto.AppConversationMessageDTO;
import com.bytechef.ee.automation.app.dto.AppConversationSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppCallLimitExceededException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppChatFileFacade;
import com.bytechef.ee.automation.app.facade.AppConversationFacade;
import com.bytechef.ee.automation.app.facade.AppExecutionFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.public_.web.rest.config.AppExecutionRestTestConfiguration;
import com.bytechef.ee.automation.app.security.AppCallRateLimiter;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppStreamAccess;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.test.context.TestSecurityContextHolder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = AppExecutionRestTestConfiguration.class)
@TestPropertySource(properties = "bytechef.edition=ee")
@WebMvcTest(AppConversationApiController.class)
class AppConversationApiControllerIntTest {

    private static final AppPrincipal APP_PRINCIPAL = new AppPrincipal(
        "public", 1L, 2L, 3L, Environment.PRODUCTION, new AppUser(41L, "ada"));
    private static final String AGENT_PATH = "/api/app/v1/agents/support";
    private static final String CHAT_PATH = AGENT_PATH + "/chat";
    private static final String CLIENT_MESSAGE_ID = "7a0c2a7e-0000-4000-8000-000000000001";
    private static final String CONVERSATION_ID = "6a0c2a7e-0000-4000-8000-000000000001";
    private static final String CONVERSATIONS_PATH = AGENT_PATH + "/conversations";
    private static final String CONVERSATION_PATH = CONVERSATIONS_PATH + "/" + CONVERSATION_ID;
    private static final String EVENTS_PATH = CONVERSATION_PATH + "/events";
    private static final String FILE_ID = "8a0c2a7e-0000-4000-8000-000000000001";
    private static final String FILES_PATH = AGENT_PATH + "/files";
    private static final String FILE_PATH = FILES_PATH + "/" + FILE_ID;
    private static final String MESSAGE_BODY =
        "{\"clientMessageId\":\"" + CLIENT_MESSAGE_ID + "\",\"text\":\"Hello\"}";
    private static final String MESSAGES_PATH = CONVERSATION_PATH + "/messages";
    private static final String ANSWER_PATH = CONVERSATION_PATH + "/requests/r1/answer";
    private static final String STOP_PATH = CONVERSATION_PATH + "/stop";
    private static final String USER_TOKEN = "user-token";

    @MockitoBean
    private AppCallRateLimiter appCallRateLimiter;

    @MockitoBean
    private AppChatFileFacade appChatFileFacade;

    @MockitoBean
    private AppConversationFacade appConversationFacade;

    @MockitoBean
    private AppExecutionFacade appExecutionFacade;

    @MockitoBean
    private ApplicationProperties applicationProperties;

    @MockitoBean
    private AppStreamAccess appStreamAccess;

    @MockitoBean
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    private final Runnable closeListener = mock(Runnable.class);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties.App app = new ApplicationProperties.App();

        ApplicationProperties.App.Chat chat = app.getChat();

        chat.setAnswerTimeLimit(Duration.ofMinutes(10));

        when(applicationProperties.getApp()).thenReturn(app);
        when(appConversationFacade.listen(eq(CONVERSATION_ID), any())).thenReturn(closeListener);
        when(appConversationFacade.sendMessage(any(), any(), any(), any(), any()))
            .thenReturn(newAnswer(AppConversationMessageState.RUNNING, ""));
        when(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).thenReturn(true);

        TestSecurityContextHolder.setAuthentication(new TestingAuthenticationToken(APP_PRINCIPAL, null));
    }

    @AfterEach
    void afterEach() {
        TestSecurityContextHolder.clearContext();
    }

    @Test
    void testChatCarriesTheAgentAndTheLatestConversation() throws Exception {
        AppConversationDTO conversation = new AppConversationDTO(
            CONVERSATION_ID, List.of(newAnswer(AppConversationMessageState.COMPLETED, "Hi")));

        when(appConversationFacade.getChat("support")).thenReturn(
            new AppChatDTO("Support", true, conversation, 8000, new AppChatFileLimitsDTO(5, 10, 20)));

        mockMvc.perform(get(CHAT_PATH))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().doesNotExist("X-ByteChef-App-Error"))
            .andExpect(
                content().json(
                    """
                        {"agentLabel": "Support", "remembers": true, "maxMessageLength": 8000,
                         "conversation": {"id": "6a0c2a7e-0000-4000-8000-000000000001", "messages": [
                           {"id": "answer-1", "role": "ASSISTANT", "state": "COMPLETED", "endReason": null,
                            "text": "Hi"}]},
                         "files": {"maxCount": 5, "maxPictureSizeBytes": 10, "maxTextSizeBytes": 20}}
                        """,
                    JsonCompareMode.STRICT));

        verify(appCallRateLimiter).countCall(APP_PRINCIPAL);
    }

    @Test
    void testConversationsAreListed() throws Exception {
        when(appConversationFacade.getConversations("support")).thenReturn(
            List.of(
                new AppConversationSummaryDTO(
                    CONVERSATION_ID, "Hello", Instant.parse("2026-12-31T10:15:30Z"), true)));

        mockMvc.perform(get(CONVERSATIONS_PATH))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$[0].id").value(CONVERSATION_ID))
            .andExpect(jsonPath("$[0].title").value("Hello"))
            .andExpect(jsonPath("$[0].isRunning").value(true))
            .andExpect(jsonPath("$[0].lastMessageDate").value("2026-12-31T10:15:30Z"));

        verify(appCallRateLimiter).countCall(APP_PRINCIPAL);
    }

    @Test
    void testConversationIsReadAndDeleted() throws Exception {
        when(appConversationFacade.getConversation(CONVERSATION_ID))
            .thenReturn(new AppConversationDTO(CONVERSATION_ID, List.of()));

        mockMvc.perform(get(CONVERSATION_PATH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(CONVERSATION_ID));

        mockMvc.perform(delete(CONVERSATION_PATH))
            .andExpect(status().isNoContent())
            .andExpect(header().string("Cache-Control", "no-store"));

        verify(appConversationFacade).deleteConversation(CONVERSATION_ID);
        verify(appCallRateLimiter).countCall(APP_PRINCIPAL);
    }

    @Test
    void testMessageIsSentWithoutFilesAndNotCountedAsACall() throws Exception {
        mockMvc.perform(sendMessage(MESSAGE_BODY))
            .andExpect(status().isAccepted())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.id").value("answer-1"))
            .andExpect(jsonPath("$.state").value("RUNNING"));

        verify(appConversationFacade).sendMessage("support", CONVERSATION_ID, CLIENT_MESSAGE_ID, "Hello", List.of());
        verifyNoInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "", "[]", "{", "{\"text\":\"Hello\"}", "{\"clientMessageId\":\"a\",\"text\":7}",
            "{\"clientMessageId\":\"a\",\"text\":\"Hello\",\"fileIds\":\"f\"}",
            "{\"clientMessageId\":\"a\",\"text\":\"Hello\",\"fileIds\":[7]}",
            "{\"clientMessageId\":\"a\",\"text\":\"Hello\",\"login\":\"bob\"}"
        })
    void testWrongMessageBodiesAreRefused(String body) throws Exception {
        mockMvc.perform(sendMessage(body))
            .andExpect(status().isBadRequest())
            .andExpect(header().string("X-ByteChef-App-Error", "true"));

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testTooLargeMessageBodyIsRefused() throws Exception {
        String text = "a".repeat(70_000);

        mockMvc.perform(sendMessage("{\"clientMessageId\":\"a\",\"text\":\"" + text + "\"}"))
            .andExpect(status().is(413))
            .andExpect(jsonPath("$.code").value("APP_CALL_TOO_LARGE"));
    }

    @Test
    void testMessageMustBeJson() throws Exception {
        mockMvc.perform(
            post(MESSAGES_PATH).contentType(MediaType.TEXT_PLAIN)
                .content(MESSAGE_BODY))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testMessageCarriesItsFiles() throws Exception {
        String body = "{\"clientMessageId\":\"" + CLIENT_MESSAGE_ID + "\",\"text\":\"Hello\",\"fileIds\":[\"" +
            FILE_ID + "\"]}";

        mockMvc.perform(sendMessage(body))
            .andExpect(status().isAccepted());

        verify(appConversationFacade).sendMessage(
            "support", CONVERSATION_ID, CLIENT_MESSAGE_ID, "Hello", List.of(FILE_ID));
    }

    @Test
    void testFileIsUploadedWithItsNameAndNotCountedAsACall() throws Exception {
        byte[] content = {
            1, 2, 3
        };
        AtomicReference<byte[]> receivedContentReference = new AtomicReference<>();

        when(appChatFileFacade.uploadFile(eq("support"), eq("račun 1.txt"), eq(OptionalLong.of(3)), any()))
            .thenAnswer(invocation -> {
                InputStream inputStream = invocation.getArgument(3);

                receivedContentReference.set(inputStream.readAllBytes());

                return new AppChatFileDTO(FILE_ID, "račun 1.txt", 3, AppConversationFileType.TEXT);
            });

        mockMvc.perform(
            post(FILES_PATH).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("X-ByteChef-File-Name", "ra%C4%8Dun%201.txt")
                .content(content))
            .andExpect(status().isCreated())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(
                content().json(
                    "{\"id\": \"" + FILE_ID + "\", \"name\": \"račun 1.txt\", \"size\": 3, \"type\": \"TEXT\"}",
                    JsonCompareMode.STRICT));

        assertThat(receivedContentReference.get()).isEqualTo(content);

        verifyNoInteractions(appCallRateLimiter);
    }

    @Test
    void testUploadNeedsAFileAndAName() throws Exception {
        mockMvc.perform(
            post(FILES_PATH).contentType(MediaType.APPLICATION_JSON)
                .header("X-ByteChef-File-Name", "a.txt")
                .content("{}"))
            .andExpect(status().isUnsupportedMediaType());

        mockMvc.perform(
            post(FILES_PATH).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content("a"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("APP_FILE_NAME_INVALID"));

        verifyNoInteractions(appChatFileFacade);
    }

    @Test
    void testFileIsGivenOutAsAnAttachment() throws Exception {
        when(appChatFileFacade.getFile(FILE_ID)).thenReturn(
            new AppChatFileContentDTO("a.txt", AppConversationFileType.TEXT, "Hello".getBytes(StandardCharsets.UTF_8)));

        MvcResult mvcResult = mockMvc.perform(get(FILE_PATH))
            .andExpect(status().isOk())
            .andExpect(content().string("Hello"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("Content-Security-Policy", "sandbox"))
            .andExpect(header().string("X-Content-Type-Options", "nosniff"))
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();

        assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;")
            .contains("a.txt");

        verify(appChatFileFacade).requireAgent("support");
        verify(appCallRateLimiter).countCall(APP_PRINCIPAL);
    }

    @Test
    void testFileIsDeleted() throws Exception {
        mockMvc.perform(delete(FILE_PATH))
            .andExpect(status().isNoContent());

        verify(appChatFileFacade).requireAgent("support");
        verify(appChatFileFacade).deleteFile(FILE_ID);
        verifyNoInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "DELETE", "GET"
    })
    void testFileIsNotReachedThroughAnAgentOutsideTheApp(String method) throws Exception {
        doThrow(new ConfigurationException("No agent", AppErrorType.APP_AGENT_NOT_FOUND)).when(appChatFileFacade)
            .requireAgent("support");

        mockMvc.perform(request(HttpMethod.valueOf(method), FILE_PATH))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("APP_AGENT_NOT_FOUND"));

        verify(appChatFileFacade, never()).deleteFile(anyString());
        verify(appChatFileFacade, never()).getFile(anyString());
    }

    @ParameterizedTest
    @CsvSource({
        "APP_FILE_NOT_FOUND, 404", "APP_FILE_NOT_READ, 500"
    })
    void testUnreadableFileIsAnError(String name, int status) throws Exception {
        AppErrorType appErrorType = "APP_FILE_NOT_FOUND".equals(name)
            ? AppErrorType.APP_FILE_NOT_FOUND : AppErrorType.APP_FILE_NOT_READ;

        when(appChatFileFacade.getFile(FILE_ID)).thenThrow(new ConfigurationException("No file", appErrorType));

        mockMvc.perform(get(FILE_PATH))
            .andExpect(status().is(status))
            .andExpect(header().doesNotExist("Content-Disposition"));
    }

    @Test
    void testRequestIsAnsweredWithoutCounting() throws Exception {
        AppChatRequestDecision appChatRequestDecision = new AppChatRequestDecision(true, null);

        when(appConversationFacade.answerRequest(CONVERSATION_ID, "r1", appChatRequestDecision)).thenReturn(
            newAnswer(AppConversationMessageState.RUNNING, "May I?"));

        mockMvc.perform(answerRequest("{\"approved\":true}"))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.text").value("May I?"))
            .andExpect(jsonPath("$.requests").doesNotExist());

        verify(appConversationFacade).requireConversation("support", CONVERSATION_ID);
        verifyNoInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "", "[]", "{", "{\"approved\":\"yes\"}",
            "{\"answers\":{}}", "{\"answers\":[7]}", "{\"answers\":[{\"optionIndexes\":[\"0\"]}]}",
            "{\"answers\":[{\"other\":7}]}", "{\"approved\":true,\"login\":\"bob\"}"
        })
    void testWrongDecisionIsRefused(String body) throws Exception {
        mockMvc.perform(answerRequest(body))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testRequestOfAnotherAgentIsNotFound() throws Exception {
        doThrow(new ConfigurationException("Conversation not found", AppErrorType.APP_CONVERSATION_NOT_FOUND))
            .when(appConversationFacade)
            .requireConversation("support", CONVERSATION_ID);

        mockMvc.perform(answerRequest("{\"approved\":true}"))
            .andExpect(status().isNotFound());

        verify(appConversationFacade, never()).answerRequest(anyString(), anyString(), any());
    }

    @Test
    void testAnswerIsStoppedWithoutCounting() throws Exception {
        mockMvc.perform(post(STOP_PATH))
            .andExpect(status().isNoContent());

        verify(appConversationFacade).stopAnswer(CONVERSATION_ID);
        verifyNoInteractions(appCallRateLimiter);
    }

    @ParameterizedTest
    @CsvSource({
        "GET, ''", "DELETE, ''", "GET, /events", "POST, /stop"
    })
    void testConversationOfAnotherAgentIsNotFound(String method, String path) throws Exception {
        doThrow(new ConfigurationException("Conversation not found", AppErrorType.APP_CONVERSATION_NOT_FOUND))
            .when(appConversationFacade)
            .requireConversation("support", CONVERSATION_ID);

        mockMvc.perform(
            request(HttpMethod.valueOf(method), CONVERSATION_PATH + path).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.code").value("APP_CONVERSATION_NOT_FOUND"));

        verify(appConversationFacade, never()).deleteConversation(anyString());
        verify(appConversationFacade, never()).getConversation(anyString());
        verify(appConversationFacade, never()).listen(anyString(), any());
        verify(appConversationFacade, never()).stopAnswer(anyString());
    }

    @Test
    void testCallWithoutAPersonNeedsASignIn() throws Exception {
        when(appConversationFacade.getChat("support"))
            .thenThrow(new ConfigurationException("A signed-in person is needed", AppErrorType.APP_USER_REQUIRED));

        mockMvc.perform(get(CHAT_PATH))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("APP_USER_REQUIRED"));
    }

    @Test
    void testTooManyCallsTellWhenToRetry() throws Exception {
        doThrow(new AppCallLimitExceededException(7)).when(appCallRateLimiter)
            .countCall(APP_PRINCIPAL);

        for (String path : List.of(CHAT_PATH, CONVERSATIONS_PATH, CONVERSATION_PATH, EVENTS_PATH)) {
            mockMvc.perform(get(path))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "7"))
                .andExpect(jsonPath("$.code").value("APP_CALL_LIMIT_EXCEEDED"));
        }

        verifyNoInteractions(appConversationFacade);
    }

    @Test
    void testUnexpectedFailureHidesItsText() throws Exception {
        when(appConversationFacade.getChat("support")).thenThrow(new IllegalStateException("password=1"));

        mockMvc.perform(get(CHAT_PATH))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("APP_EXECUTION_FAILED"))
            .andExpect(jsonPath("$.message").value("The call failed"));
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
            "POST|/chat|GET", "PUT|/conversations|GET", "POST|/conversations/c|DELETE,GET",
            "POST|/conversations/c/events|GET", "GET|/conversations/c/messages|POST",
            "GET|/conversations/c/requests/r/answer|POST", "DELETE|/conversations/c/stop|POST", "GET|/files|POST",
            "PUT|/files/f|DELETE,GET"
        })
    void testOtherMethodsAreNotAllowed(String method, String path, String allowedMethods) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), AGENT_PATH + path))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string("Allow", allowedMethods))
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(appConversationFacade);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "/files/f/content", "/conversations/c/requests", "/conversations/c/messages/m"
    })
    void testUnknownPathsAreNotFound(String path) throws Exception {
        mockMvc.perform(get(AGENT_PATH + path))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "*/*", "application/json", "text/event-stream"
    })
    void testAnswerIsStreamed(String accept) throws Exception {
        MvcResult mvcResult = openEvents(accept);

        AppChatListener appChatListener = getAppChatListener();

        appChatListener.onSnapshot(newAnswer(AppConversationMessageState.RUNNING, "Hel"));
        appChatListener.onText(3, "lo");
        appChatListener.onWorking();
        appChatListener.onEnd(newAnswer(AppConversationMessageState.COMPLETED, "Hello"));

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("X-Accel-Buffering", "no"));

        String events = readEvents(mvcResult);

        assertThat(events).containsSubsequence(
            "event:snapshot", "\"text\":\"Hel\"", "event:text", "\"offset\":3", "event:working", "event:done",
            "\"text\":\"Hello\"");

        verify(appStreamAccess).isAllowed(APP_PRINCIPAL, USER_TOKEN);
    }

    @Test
    void testFailedAnswerEndsTheStream() throws Exception {
        MvcResult mvcResult = openEvents("text/event-stream");

        AppChatListener appChatListener = getAppChatListener();

        appChatListener.onEnd(newAnswer(AppConversationMessageState.FAILED, ""));

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        assertThat(readEvents(mvcResult)).contains("event:failed");
    }

    @Test
    void testStreamEndsWhenThePersonLosesAccess() throws Exception {
        MvcResult mvcResult = openEvents("text/event-stream");

        AppChatListener appChatListener = getAppChatListener();

        when(appStreamAccess.isAllowed(APP_PRINCIPAL, USER_TOKEN)).thenReturn(false);

        assertThatThrownBy(appChatListener::onWorking).isInstanceOf(AccessDeniedException.class);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        assertThat(readEvents(mvcResult)).isEmpty();
    }

    @Test
    void testClosedConnectionRemovesTheListener() throws Exception {
        MvcResult mvcResult = openEvents("text/event-stream");

        MockHttpServletRequest request = mvcResult.getRequest();

        MockAsyncContext mockAsyncContext = (MockAsyncContext) Objects.requireNonNull(request.getAsyncContext());

        verifyNoInteractions(closeListener);

        mockAsyncContext.complete();

        verify(closeListener, atLeastOnce()).run();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTheApiDescriptionFitsTheRoutesAndTheAnswers() throws IOException {
        Map<String, Object> description = new Yaml().load(Files.readString(Path.of("openapi.yaml")));

        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) description.get("paths");
        Set<String> describedRoutes = new TreeSet<>();

        for (Map.Entry<String, Map<String, Object>> entry : paths.entrySet()) {
            String path = entry.getKey();

            if (path.startsWith("/agents/")) {
                Map<String, Object> operations = entry.getValue();

                for (String method : operations.keySet()) {
                    describedRoutes.add(method.toUpperCase(Locale.ROOT) + " /api/app/v1" + path);
                }
            }
        }

        assertThat(getRegisteredRoutes()).hasSize(11)
            .isEqualTo(describedRoutes);

        Map<String, Object> components = (Map<String, Object>) description.get("components");

        Map<String, Map<String, Object>> schemas = (Map<String, Map<String, Object>>) components.get("schemas");

        Map<String, Class<?>> recordClasses = Map.of(
            "AppChat", AppChatDTO.class, "AppChatFile", AppChatFileDTO.class, "AppChatFileLimits",
            AppChatFileLimitsDTO.class, "AppConversation", AppConversationDTO.class, "AppConversationMessage",
            AppConversationMessageDTO.class, "AppConversationSummary", AppConversationSummaryDTO.class);

        recordClasses.forEach((name, recordClass) -> {
            Map<String, Object> schema = schemas.get(name);

            Map<String, Object> properties = (Map<String, Object>) schema.get("properties");

            assertThat(properties.keySet()).containsExactlyInAnyOrderElementsOf(
                Arrays.stream(recordClass.getRecordComponents())
                    .map(RecordComponent::getName)
                    .toList());
        });

        Map<String, Enum<?>[]> enumValues = Map.of(
            "AppChatFileType", AppConversationFileType.values(), "AppConversationEndReason",
            AppConversationEndReason.values(), "AppConversationMessageRole", AppConversationMessageRole.values(),
            "AppConversationMessageState", AppConversationMessageState.values());

        enumValues.forEach((name, values) -> {
            Map<String, Object> schema = schemas.get(name);

            List<String> names = (List<String>) schema.get("enum");

            assertThat(names).containsExactlyInAnyOrderElementsOf(
                Arrays.stream(values)
                    .map(Enum::name)
                    .toList());
        });
    }

    private Set<String> getRegisteredRoutes() {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = requestMappingHandlerMapping.getHandlerMethods();
        Set<String> registeredRoutes = new TreeSet<>();

        handlerMethods.forEach((requestMappingInfo, handlerMethod) -> {
            if (AppConversationApiController.class.equals(handlerMethod.getBeanType())) {
                for (RequestMethod requestMethod : requestMappingInfo.getMethodsCondition()
                    .getMethods()) {

                    for (String pattern : requestMappingInfo.getPatternValues()) {
                        registeredRoutes.add(requestMethod + " " + pattern);
                    }
                }
            }
        });

        return registeredRoutes;
    }

    private AppChatListener getAppChatListener() {
        ArgumentCaptor<AppChatListener> listenerCaptor = ArgumentCaptor.forClass(AppChatListener.class);

        verify(appConversationFacade).listen(eq(CONVERSATION_ID), listenerCaptor.capture());

        return listenerCaptor.getValue();
    }

    private static AppConversationMessageDTO newAnswer(AppConversationMessageState state, String text) {
        return new AppConversationMessageDTO(
            "answer-1", AppConversationMessageRole.ASSISTANT, state, null, text, List.of(), List.of());
    }

    private static MockHttpServletRequestBuilder answerRequest(String body) {
        return post(ANSWER_PATH).contentType(MediaType.APPLICATION_JSON)
            .content(body);
    }

    private MvcResult openEvents(String accept) throws Exception {
        return mockMvc.perform(
            get(EVENTS_PATH).header("Accept", accept)
                .header("X-ByteChef-User-Token", USER_TOKEN))
            .andExpect(request -> assertThat(
                request.getRequest()
                    .isAsyncStarted()).isTrue())
            .andReturn();
    }

    private static String readEvents(MvcResult mvcResult) throws Exception {
        MockHttpServletResponse response = mvcResult.getResponse();

        return response.getContentAsString();
    }

    private static MockHttpServletRequestBuilder sendMessage(String body) {
        return post(MESSAGES_PATH).contentType(MediaType.APPLICATION_JSON)
            .content(body);
    }
}
