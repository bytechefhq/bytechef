import {
    AppendMessage,
    AssistantRuntimeProvider,
    CompositeAttachmentAdapter,
    SimpleImageAttachmentAdapter,
    SimpleTextAttachmentAdapter,
    Suggestions,
    ThreadMessageLike,
    useAui,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {ReactNode, memo, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useShallow} from 'zustand/shallow';

import {useChatStore} from '@/stores/useChatStore';
import type {PendingApprovalI} from '@/stores/useChatStore';
import {ApprovalResolutionContext} from '@/components/approvalResolutionContext';
import {useSSE} from '@/hooks/useSSE';
import {useAutomationChatVoiceSession} from '@/hooks/useAutomationChatVoiceSession';
import {checkVoiceSupport} from '@/lib/BrowserVoiceSession';
import {createWebhookVoiceAdapter} from '@/lib/ByteChefRealtimeVoiceAdapter';
import {extractStreamChunk} from '@/utils/stream-utils';
import {drainSseResponse} from '@/utils/sse-parser';
import {canRenderApprovalFormInChat} from '@/utils/approval-form';
import {
    ApprovalRequestEventI,
    AskUserQuestionEventI,
    formatApprovalRequest,
    formatAskUserQuestion,
    getApprovalResumeUrl,
    getResolvedMessage,
    isAcceptedResumeResponse,
    isAnswerRequest,
    toApprovalResumeError,
    isEventStreamResponse,
} from '@/utils/approval-utils';
import {hasLastAssistantMessageText} from '@/utils/message-utils';
import {AutomationChatContext} from '@/hooks/useAutomationChatConfig';
import type {AutomationChatConfig} from '@/types';

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => {
    return message;
};

const ERROR_MESSAGE = 'Something went wrong. Please try again.';
const WAITING_MESSAGE = 'The workflow is waiting for a response before it can continue.';

const attachmentAdapter = new CompositeAttachmentAdapter([
    new SimpleImageAttachmentAdapter(),
    new SimpleTextAttachmentAdapter(),
]);

const getByteChefOrigin = (webhookUrl: string): string => {
    try {
        return new URL(webhookUrl, window.location.href).origin;
    } catch {
        return '';
    }
};

type AutomationChatProviderProps = {
    children: ReactNode;
    config: AutomationChatConfig;
};

export const AutomationChatProvider = memo(function AutomationChatProvider({
    children,
    config,
}: AutomationChatProviderProps) {
    const {
        chatMode = false,
        description = 'How can I help you today?',
        suggestions,
        title = 'Hello there!',
        voiceMode = false,
        voiceWebhookUrl,
        webhookUrl,
    } = config;

    const voiceUnsupportedReason = useMemo(() => checkVoiceSupport(), []);
    const browserSupportsVoice = voiceUnsupportedReason === null;

    const voiceEnabled = Boolean(voiceWebhookUrl) && browserSupportsVoice;

    const realtimeVoiceAdapter = useMemo(
        () => (voiceMode ? createWebhookVoiceAdapter(webhookUrl) : undefined),
        [voiceMode, webhookUrl]
    );

    // Automatically detect SSE mode based on URL ending
    const sseEnabled = webhookUrl.endsWith('/sse');

    const [isRunning, setIsRunning] = useState(false);
    const [streamRequest, setStreamRequest] = useState<{
        url: string;
        init?: RequestInit;
    } | null>(null);

    const approvalCardShownRef = useRef(false);

    const {appendToLastAssistantMessage, messages, setLastAssistantMessageContent, setMessage, setResumeUrl} =
        useChatStore(
            useShallow((state) => ({
                appendToLastAssistantMessage: state.appendToLastAssistantMessage,
                messages: state.messages,
                setLastAssistantMessageContent: state.setLastAssistantMessageContent,
                setMessage: state.setMessage,
                setResumeUrl: state.setResumeUrl,
            }))
        );

    const voice = useAutomationChatVoiceSession({
        onEvent: (event) => {
            if (event.type === 'transcript_final' && typeof event.text === 'string' && event.text.length > 0) {
                setMessage({content: event.text, role: 'user'});
            } else if (event.type === 'assistant_text' && typeof event.text === 'string') {
                if (event.done) {
                    return;
                }

                appendToLastAssistantMessage(event.text);
            }
        },
        voiceWebhookUrl: voiceWebhookUrl ?? '',
    });

    useEffect(() => {
        if (voice.status === 'active' || voice.status === 'connecting') {
            setStreamRequest(null);
            setIsRunning(false);
        }
    }, [voice.status]);

    const contextValue = useMemo(
        () => ({
            byteChefOrigin: getByteChefOrigin(webhookUrl),
            chatMode,
            description,
            suggestions,
            title,
            voice: voiceEnabled ? voice : undefined,
            voiceEnabled,
            voiceMode,
            webhookUrl,
        }),
        [chatMode, description, suggestions, title, voice, voiceEnabled, voiceMode, webhookUrl]
    );

    const showErrorMessage = useCallback(() => {
        if (hasLastAssistantMessageText(useChatStore.getState().messages)) {
            appendToLastAssistantMessage(`\n\n${ERROR_MESSAGE}`);
        } else {
            setLastAssistantMessageContent(ERROR_MESSAGE);
        }
    }, [appendToLastAssistantMessage, setLastAssistantMessageContent]);

    const handleError = useCallback(
        (data: unknown) => {
            console.error('The workflow run failed:', data);

            showErrorMessage();
            setIsRunning(false);
            setStreamRequest(null);
        },
        [showErrorMessage]
    );

    const handleResult = useCallback(
        (data: unknown) => {
            console.log('[AutomationChatProvider] handleResult called with:', data);

            // Skip empty data - don't close stream yet
            if (!data || (typeof data === 'string' && data.trim().length === 0)) {
                console.log('[AutomationChatProvider] Skipping empty data');
                return;
            }

            try {
                const resultData = typeof data === 'string' ? JSON.parse(data) : (data as {message: string});

                const message = resultData?.message ?? '';

                console.log('[AutomationChatProvider] Result message:', message);

                // Do not overwrite streamed content with empty final text
                if (message && message.trim().length > 0) {
                    setLastAssistantMessageContent(message);
                }

                // Only close stream after successfully processing non-empty data
                setIsRunning(false);
                setStreamRequest(null);
            } catch (error) {
                console.error('Failed to parse workflow result:', error);
                setIsRunning(false);
                setStreamRequest(null);
            }
        },
        [setLastAssistantMessageContent]
    );

    const handleStream = useCallback(
        (data: unknown) => {
            console.log('[AutomationChatProvider] handleStream called with:', data);
            const chunk = extractStreamChunk(data);

            console.log('[AutomationChatProvider] Extracted chunk:', chunk);

            if (chunk) {
                appendToLastAssistantMessage(chunk);
            }
        },
        [appendToLastAssistantMessage]
    );

    const handleAskUserQuestion = useCallback(
        (data: unknown) => {
            if (!data || typeof data !== 'object') {
                return;
            }

            const event = data as AskUserQuestionEventI;
            const formatted = formatAskUserQuestion(event);

            if (formatted) {
                setLastAssistantMessageContent(formatted);
            }

            setResumeUrl(event.resumeUrl ?? null);
            setIsRunning(false);
            setStreamRequest(null);
        },
        [setLastAssistantMessageContent, setResumeUrl]
    );

    const handleApprovalRequest = useCallback(
        (data: unknown) => {
            if (!data || typeof data !== 'object' || !('resumeId' in data)) {
                return;
            }

            const event = data as ApprovalRequestEventI;

            const inputs = Array.isArray(event.inputs) ? event.inputs : [];
            const approvalResumeUrl = getApprovalResumeUrl(event, webhookUrl);

            if (approvalResumeUrl && canRenderApprovalFormInChat(inputs)) {
                approvalCardShownRef.current = true;

                useChatStore.getState().setPendingApproval({
                    expiresAt: event.expiresAt,
                    formDescription: event.formDescription,
                    formTitle: event.formTitle,
                    formUrl: event.formUrl,
                    inputs: inputs.length > 0 ? inputs : undefined,
                    requestKind: event.requestKind,
                    resumeUrl: approvalResumeUrl,
                });
            } else {
                setMessage({content: formatApprovalRequest(event), role: 'assistant'});
            }

            setIsRunning(false);
            setStreamRequest(null);
        },
        [setMessage, webhookUrl]
    );

    const handleSuspended = useCallback(() => {
        if (!approvalCardShownRef.current && !hasLastAssistantMessageText(useChatStore.getState().messages)) {
            setLastAssistantMessageContent(WAITING_MESSAGE);
        }

        setIsRunning(false);
        setStreamRequest(null);
    }, [setLastAssistantMessageContent]);

    const eventHandlers = useMemo(
        () => ({
            approval_request: handleApprovalRequest,
            ask_user_question: handleAskUserQuestion,
            error: handleError,
            result: handleResult,
            stream: handleStream,
            suspended: handleSuspended,
            message: handleResult, // Handle default SSE 'message' events as results
        }),
        [handleApprovalRequest, handleAskUserQuestion, handleError, handleResult, handleStream, handleSuspended]
    );

    const resolveApproval = useCallback(
        async (pendingApproval: PendingApprovalI, payload: Record<string, unknown>) => {
            const response = await fetch(pendingApproval.resumeUrl, {
                body: JSON.stringify(payload),
                headers: {Accept: 'text/event-stream', 'Content-Type': 'application/json'},
                method: 'POST',
            });

            if (!isAcceptedResumeResponse(response)) {
                throw await toApprovalResumeError(response, isAnswerRequest(pendingApproval.requestKind));
            }

            useChatStore.getState().setPendingApproval(null);
            setMessage({
                content: getResolvedMessage(pendingApproval, payload),
                role: 'assistant',
            });

            if (isEventStreamResponse(response)) {
                approvalCardShownRef.current = false;

                setIsRunning(true);
                setMessage({content: '', role: 'assistant'});

                void drainSseResponse(response, eventHandlers)
                    .catch((drainError) => {
                        console.error('Failed to stream the resumed run:', drainError);

                        showErrorMessage();
                    })
                    .finally(() => setIsRunning(false));
            }
        },
        [eventHandlers, setMessage, showErrorMessage]
    );

    const approvalResolution = useMemo(() => ({resolveApproval}), [resolveApproval]);

    const onNew = useCallback(
        async (message: AppendMessage) => {
            if (message.content[0]?.type !== 'text') {
                throw new Error('Only text messages are supported');
            }

            const input = message.content[0].text;

            const currentResumeUrl = useChatStore.getState().resumeUrl;

            approvalCardShownRef.current = false;

            if (currentResumeUrl) {
                useChatStore.getState().setResumeUrl(null);

                setMessage({attachments: [...(message.attachments ?? [])], content: input, role: 'user'});
                setIsRunning(true);

                const headers: Record<string, string> = sseEnabled
                    ? {Accept: 'text/event-stream', 'Content-Type': 'application/json'}
                    : {'Content-Type': 'application/json'};

                try {
                    const response = await fetch(currentResumeUrl, {
                        body: JSON.stringify({message: input}),
                        headers,
                        method: 'POST',
                    });

                    if (!isAcceptedResumeResponse(response)) {
                        throw new Error(`Resume request was not accepted (status ${response.status})`);
                    }

                    if (isEventStreamResponse(response)) {
                        setMessage({content: '', role: 'assistant'});

                        await drainSseResponse(response, eventHandlers);
                    } else {
                        const result = (await response.json().catch(() => null)) as {message?: string} | null;
                        const responseText = result?.message ?? 'Answer submitted. The workflow will resume.';

                        setMessage({content: responseText, role: 'assistant'});
                    }
                } catch (error) {
                    console.error('Failed to submit answer to resume URL:', error);

                    setMessage({
                        content: 'Failed to submit your answer. Please try again.',
                        role: 'assistant',
                    });
                } finally {
                    setIsRunning(false);
                }

                return;
            }

            setMessage({attachments: [...(message.attachments ?? [])], content: input, role: 'user'});
            setIsRunning(true);

            const formData = new FormData();

            const conversationId = useChatStore.getState().conversationId;

            formData.append('conversationId', conversationId ?? '');
            formData.append('message', input ?? '');

            for (const attachment of message.attachments ?? []) {
                if (attachment.file) {
                    formData.append('attachments', attachment.file, attachment.name);
                }
            }

            if (sseEnabled) {
                setMessage({content: '', role: 'assistant'});

                setStreamRequest({
                    init: {
                        body: formData,
                        method: 'POST',
                    },
                    url: webhookUrl,
                });
            } else {
                // Non-SSE mode: regular HTTP fetch
                try {
                    const result = await fetch(webhookUrl, {
                        body: formData,
                        method: 'POST',
                    }).then(async (res) => {
                        if (res.status >= 400) {
                            const result = await res.json();

                            return {
                                error: {
                                    detail: result.detail,
                                    message: 'An error occurred',
                                },
                            };
                        } else {
                            return res.json();
                        }
                    });

                    const content =
                        result?.message ??
                        (result?.error
                            ? (result.error.message ?? 'An error occurred') +
                              (result.error.detail ? '\n' + result.error.detail : '')
                            : 'An unknown error occurred');

                    setMessage({
                        content,
                        role: 'assistant',
                    });
                } catch (error) {
                    console.error('Failed to send the message:', error);

                    setMessage({content: ERROR_MESSAGE, role: 'assistant'});
                } finally {
                    setIsRunning(false);
                }
            }
        },
        [eventHandlers, setMessage, sseEnabled, webhookUrl]
    );

    const runtime = useExternalStoreRuntime(
        useMemo(
            () => ({
                adapters: {
                    attachments: attachmentAdapter,
                    ...(realtimeVoiceAdapter ? {voice: realtimeVoiceAdapter} : {}),
                },
                convertMessage,
                isRunning,
                messages,
                onNew,
            }),
            [isRunning, messages, onNew, realtimeVoiceAdapter]
        )
    );

    const aui = useAui({suggestions: Suggestions(suggestions ?? [])}, {parent: null});

    const {connectionState, error: connectionError} = useSSE(sseEnabled ? streamRequest : null, {eventHandlers});

    useEffect(() => {
        if (sseEnabled && connectionState === 'ERROR') {
            console.error('The request failed:', connectionError);

            showErrorMessage();
        }

        if (sseEnabled && (connectionState === 'CLOSED' || connectionState === 'ERROR')) {
            setIsRunning(false);
        }
    }, [connectionError, connectionState, showErrorMessage, sseEnabled]);

    return (
        <AutomationChatContext.Provider value={contextValue}>
            <ApprovalResolutionContext.Provider value={approvalResolution}>
                <AssistantRuntimeProvider aui={aui} runtime={runtime}>
                    {children}
                </AssistantRuntimeProvider>
            </ApprovalResolutionContext.Provider>
        </AutomationChatContext.Provider>
    );
});
