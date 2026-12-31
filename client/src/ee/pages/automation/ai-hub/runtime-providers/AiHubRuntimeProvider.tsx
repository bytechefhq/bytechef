import {
    AI_HUB_CHATS_QUERY_KEY,
    AI_HUB_CHAT_ARTIFACTS_QUERY_KEY,
    AI_HUB_CLOSED_REQUESTS_QUERY_KEY,
    isWebhookBridgedChat,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useFollowWorkflowChatRequests} from '@/ee/pages/automation/ai-hub/chats/hooks/useFollowWorkflowChatRequests';
import {useGenerateAiHubChatTitle} from '@/ee/pages/automation/ai-hub/chats/hooks/useGenerateAiHubChatTitle';
import useRecordReferencedArtifacts from '@/ee/pages/automation/ai-hub/chats/hooks/useRecordReferencedArtifacts';
import {reloadChat, showChat} from '@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {
    findToolApprovalToolName,
    toToolApprovalConflictResolution,
} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {projectToolApprovalParts} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {
    getUndecidedWorkflowApprovalIds,
    hasWorkflowApproval,
    toApprovalRequestData,
    toApprovalRequestPart,
} from '@/ee/pages/automation/ai-hub/chats/workflowApproval';
import {
    type AiHubSelectedSkillI,
    aiHubComposerStore,
} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {AI_HUB_SUGGESTIONS} from '@/ee/pages/automation/ai-hub/messages/aiHubSuggestions';
import {
    type AiHubReferencedResourceI,
    toReferencedResources,
} from '@/ee/pages/automation/ai-hub/messages/referencedResources';
import {
    AI_HUB_RESOURCES,
    DATA_TABLE_QUERY_KEYS,
    findResourceKindByOpenToolName,
    invalidateAiHubResourceQueries,
} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {attachToInFlightRun} from '@/ee/pages/automation/ai-hub/runtime-providers/inFlightRunClient';
import {
    aiHubRunStateStore,
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {sanitizeAssistantMessages} from '@/ee/pages/automation/ai-hub/runtime-providers/stripLeakedToolMarkup';
import {isParsedToolResultValue} from '@/ee/pages/automation/ai-hub/runtime-providers/toolResultValue';
import {generateMessageId} from '@/ee/pages/automation/ai-hub/stores/messageId';
import {aiHubAppSelectionStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubAppSelectionStore';
import {MODE, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {
    type AiHubResourceTabKindType,
    type AiHubTabKindType,
    aiHubTabsStore,
    getActiveAppId,
    getTabResourceId,
    isTabInContext,
    isTabVisibleToAgent,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import refreshAgentAfterExternalChange from '@/pages/automation/agents/utils/refreshAgentAfterExternalChange';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiChatIdContext} from '@/shared/components/ai-chat/aiChatIdContext';
import {ApprovalResolutionContext} from '@/shared/components/ai-chat/approvalResolutionContext';
import {AskUserQuestionDataI} from '@/shared/components/ai-chat/messages/AskUserQuestionMessage';
import {
    RUN_ERROR_CODE_ACCESS_DENIED,
    RUN_ERROR_CODE_CHAT_NOT_FOUND,
    toRunErrorData,
} from '@/shared/components/ai-chat/messages/toRunErrorData';
import {parseJson, toToolResultDataPart} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {
    ToolCallEntryI,
    aiChatToolCallStore,
    isRunningToolCall,
    useAiChatToolCallStore,
} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {
    resolveRememberedModel,
    resolveSelectedReasoningEffort,
} from '@/shared/components/ai/model-picker/resolveRememberedModel';
import {
    type AiChatMessageFeedbackRatingType,
    type AnalyticsI,
    useAnalytics,
    useIsAnalyticsEnabled,
} from '@/shared/hooks/useAnalytics';
import {
    AiHubChatsQuery,
    AiProviderCatalogQuery,
    useAiProviderCatalogQuery,
    useCancelAiHubRunMutation,
    useCreateAiHubChatMutation,
    useDecideAiHubWorkflowChatApprovalMutation,
    useResolveAiHubToolApprovalMutation,
    useTruncateAiHubChatMessagesMutation,
    useUpdateAiHubChatMutation,
} from '@/shared/middleware/graphql';
import {GraphQLHttpError, GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {WorkflowNodeOutputKeys} from '@/shared/queries/platform/workflowNodeOutputs.queries';
import {WorkflowTestConfigurationKeys} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {getCookie} from '@/shared/util/cookie-utils';
import {getRandomId} from '@/shared/util/random-utils';
import {AgentSubscriber, HttpAgent} from '@ag-ui/client';
import {contentToText} from '@ag-ui/core';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    type RespondToToolApprovalOptions,
    type ThreadMessage,
    ThreadMessageLike,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {QueryClient, useQueryClient} from '@tanstack/react-query';
import {ReactNode, useCallback, useEffect, useMemo, useRef} from 'react';
import {toast} from 'sonner';
import {useShallow} from 'zustand/react/shallow';

const AI_HUB_AGENT_ID = 'AI_HUB';

export const TURN_IN_FLIGHT_MESSAGE = 'A turn is already running in this chat.';

const TURN_IN_FLIGHT_REASON = 'TURN_IN_FLIGHT';

const TURN_IN_FLIGHT_RETRY_COUNT = 10;

const TURN_IN_FLIGHT_RETRY_INTERVAL_MS = 500;

async function retryWhileTurnInFlight<T>(submit: () => Promise<T>): Promise<T> {
    for (let retryIndex = 0; ; retryIndex++) {
        try {
            return await submit();
        } catch (error) {
            if (!(error instanceof Error) || error.message !== TURN_IN_FLIGHT_REASON) {
                throw error;
            }

            if (retryIndex === TURN_IN_FLIGHT_RETRY_COUNT) {
                throw new Error(TURN_IN_FLIGHT_MESSAGE, {cause: error});
            }
        }

        await new Promise((resolve) => setTimeout(resolve, TURN_IN_FLIGHT_RETRY_INTERVAL_MS));
    }
}

const WORKSPACE_NOT_READY_MESSAGE = 'The workspace is still loading. Send again in a moment.';

export const EDIT_NOT_SENT_MESSAGE =
    'The chat changed while your edit was being saved, so the edited message was not sent. Open the chat to send it again.';

export const AI_HUB_APPLIED_SKILLS_EVENT_NAME = 'ai-hub-applied-skills';

const APPROVAL_REQUEST_EVENT_NAME = 'approval_request';

const ASK_WORKFLOW_QUESTION_EVENT_NAME = 'ask-workflow-question';

export const SUBAGENT_PROGRESS_EVENT_NAME = 'subagent-progress';

type SubagentProgressPhaseType = 'done' | 'failed' | 'started' | 'step';

interface SubagentProgressEventI {
    phase: SubagentProgressPhaseType;
    subagentName: string;
    text: string;
    toolCallId?: string;
}

const SUBAGENT_PROGRESS_PHASES: ReadonlySet<string> = new Set(['done', 'failed', 'started', 'step']);

const SKILL_RESOURCE_KIND = 'skill';

const RUN_HELD_ELSEWHERE_MAX_WAIT_MS = 30 * 60 * 1000;

const RUN_HELD_ELSEWHERE_RETRY_DELAY_MS = 1500;

interface ContinuationAttachOptionsI {
    onNothingReceived: () => void;
    runId: string;
}

function removeMessage(messageId: string) {
    useAiHubStore.setState((state) => ({
        messages: state.messages.filter((message) => message.id !== messageId),
    }));
}

const toSkillResources = (skills: AiHubSelectedSkillI[]): AiHubReferencedResourceI[] =>
    skills.map((skill) => ({id: skill.id, kind: SKILL_RESOURCE_KIND, name: skill.name}));

const getMessageReferencedResources = (message: ThreadMessageLike): AiHubReferencedResourceI[] =>
    toReferencedResources(message.metadata?.custom?.referencedResources);

const getMessageSkills = (message: ThreadMessageLike): AiHubSelectedSkillI[] =>
    getMessageReferencedResources(message)
        .filter((resource) => resource.kind === SKILL_RESOURCE_KIND)
        .map((resource) => ({id: resource.id, name: resource.name}));

const toAppliedSkills = (value: unknown): AiHubSelectedSkillI[] | null => {
    const skills = (value as {skills?: unknown} | null | undefined)?.skills;

    if (!Array.isArray(skills)) {
        return null;
    }

    return skills
        .filter(
            (skill): skill is AiHubSelectedSkillI =>
                skill != null && typeof skill.id === 'string' && typeof skill.name === 'string'
        )
        .map((skill) => ({id: skill.id, name: skill.name}));
};

function replaceLastUserMessageSkills(skills: AiHubSelectedSkillI[]) {
    useAiHubStore.setState((state) => {
        const userMessageIndex = state.messages.findLastIndex((message) => message.role === 'user');

        if (userMessageIndex < 0) {
            return state;
        }

        const userMessage = state.messages[userMessageIndex];
        const referencedResources = [
            ...getMessageReferencedResources(userMessage).filter((resource) => resource.kind !== SKILL_RESOURCE_KIND),
            ...toSkillResources(skills),
        ];

        const messages = [...state.messages];

        messages[userMessageIndex] = {
            ...userMessage,
            metadata: {
                ...userMessage.metadata,
                custom: {...userMessage.metadata?.custom, referencedResources},
            },
        };

        return {messages};
    });
}

type OpenChatTabResultType =
    {chatId: number; opened: true; threadId: string; title: string | null} | {error: string; opened: false};

type OpenAiAgentTabResultType = {aiAgentId: string; name: string; opened: true} | {error: string; opened: false};

type OpenCodeWorkflowTabResultType =
    {language: string; name: string; opened: true; projectId: string} | {error: string; opened: false};

type OpenCustomComponentTabResultType =
    {customComponentId: string; name: string; opened: true} | {error: string; opened: false};

type OpenResourceTabResultType = {name: string; opened: true; resourceId: string} | {error: string; opened: false};

type OpenWorkflowTabResultType =
    | {name: string; opened: true; projectId: string; projectWorkflowId: number; workflowId: string}
    | {error: string; opened: false};

interface ToolCallErrorResultI {
    error: string;
}

const validateOpenCodeWorkflowTabResult = (raw: unknown): OpenCodeWorkflowTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;

    if (
        record.opened === true &&
        typeof record.projectId === 'string' &&
        typeof record.language === 'string' &&
        typeof record.name === 'string'
    ) {
        return {language: record.language, name: record.name, opened: true, projectId: record.projectId};
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const validateOpenCustomComponentTabResult = (raw: unknown): OpenCustomComponentTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;

    if (record.opened === true && typeof record.customComponentId === 'string' && typeof record.name === 'string') {
        return {customComponentId: record.customComponentId, name: record.name, opened: true};
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const validateOpenAiAgentTabResult = (raw: unknown): OpenAiAgentTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;

    if (record.opened === true && typeof record.aiAgentId === 'string' && typeof record.name === 'string') {
        return {aiAgentId: record.aiAgentId, name: record.name, opened: true};
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const validateOpenResourceTabResult = (raw: unknown, idArgument: string): OpenResourceTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;
    const resourceId = record[idArgument];

    if (record.opened === true && typeof resourceId === 'string' && typeof record.name === 'string') {
        return {name: record.name, opened: true, resourceId};
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const validateOpenWorkflowTabResult = (raw: unknown): OpenWorkflowTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;

    if (
        record.opened === true &&
        typeof record.workflowId === 'string' &&
        typeof record.projectId === 'string' &&
        typeof record.projectWorkflowId === 'number' &&
        typeof record.name === 'string'
    ) {
        return {
            name: record.name,
            opened: true,
            projectId: record.projectId,
            projectWorkflowId: record.projectWorkflowId,
            workflowId: record.workflowId,
        };
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const validateOpenChatTabResult = (raw: unknown): OpenChatTabResultType | null => {
    if (typeof raw !== 'object' || raw === null) {
        return null;
    }

    const record = raw as Record<string, unknown>;

    if (record.opened === true && typeof record.threadId === 'string' && typeof record.chatId === 'number') {
        return {
            chatId: record.chatId,
            opened: true,
            threadId: record.threadId,
            title: typeof record.title === 'string' ? record.title : null,
        };
    }

    return {error: typeof record.error === 'string' ? record.error : 'tool reported opened:false', opened: false};
};

const toWorkflowQuestionOption = (
    value: unknown
): AskUserQuestionDataI['questions'][number]['options'][number] | null => {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const option = value as {description?: unknown; label?: unknown};

    if (typeof option.label !== 'string') {
        return null;
    }

    if (option.description === undefined) {
        return {label: option.label};
    }

    if (typeof option.description !== 'string') {
        return null;
    }

    return {description: option.description, label: option.label};
};

const toWorkflowQuestion = (value: unknown): AskUserQuestionDataI['questions'][number] | null => {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const question = value as {header?: unknown; multiSelect?: unknown; options?: unknown; question?: unknown};

    if (typeof question.question !== 'string' || question.question.trim().length === 0) {
        return null;
    }

    const options = Array.isArray(question.options)
        ? question.options.map(toWorkflowQuestionOption).filter((option) => option !== null)
        : [];

    return {
        header: typeof question.header === 'string' ? question.header : undefined,
        multiSelect: question.multiSelect === true,
        options,
        question: question.question,
    };
};

const toSubagentProgressEvent = (value: unknown): SubagentProgressEventI | null => {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const record = value as {phase?: unknown; subagentName?: unknown; text?: unknown; toolCallId?: unknown};

    if (
        typeof record.phase !== 'string' ||
        !SUBAGENT_PROGRESS_PHASES.has(record.phase) ||
        typeof record.subagentName !== 'string' ||
        typeof record.text !== 'string'
    ) {
        return null;
    }

    return {
        phase: record.phase as SubagentProgressPhaseType,
        subagentName: record.subagentName,
        text: record.text,
        toolCallId: typeof record.toolCallId === 'string' ? record.toolCallId : undefined,
    };
};

const toWorkflowQuestionData = (value: unknown): AskUserQuestionDataI | null => {
    if (typeof value !== 'object' || value === null) {
        return null;
    }

    const record = value as {questions?: unknown; resumeUrl?: unknown};

    if (!Array.isArray(record.questions)) {
        return null;
    }

    const questions = record.questions.map(toWorkflowQuestion).filter((question) => question !== null);

    if (questions.length === 0) {
        return null;
    }

    return {
        answerFormat: 'plain',
        awaitingAnswer: typeof record.resumeUrl === 'string' && record.resumeUrl.length > 0,
        kind: 'ask-user-question',
        questions,
    };
};

export function isTurnInFlightError(source: {message?: string; payload?: unknown} | null | undefined): boolean {
    return readTurnErrorReason(source) === TURN_IN_FLIGHT_REASON;
}

export function isChatNotFoundTurnError(source: {message?: unknown; payload?: unknown} | null | undefined): boolean {
    return readTurnErrorReason(source) === RUN_ERROR_CODE_CHAT_NOT_FOUND;
}

function readTurnErrorReason(source: {message?: unknown; payload?: unknown} | null | undefined): string | undefined {
    if (!source) {
        return undefined;
    }

    const readReason = (body: unknown) => {
        const reason = body != null && typeof body === 'object' ? (body as {detail?: unknown}).detail : undefined;

        return typeof reason === 'string' ? reason : undefined;
    };

    const payloadReason = readReason(source.payload);

    if (payloadReason !== undefined || typeof source.message !== 'string') {
        return payloadReason;
    }

    const jsonStart = source.message.indexOf('{');

    if (jsonStart < 0) {
        return undefined;
    }

    try {
        return readReason(JSON.parse(source.message.slice(jsonStart)));
    } catch {
        return undefined;
    }
}

export function isForbiddenTurnError(source: {message?: unknown; status?: unknown} | null | undefined): boolean {
    if (!source) {
        return false;
    }

    return source.status === 403 || (typeof source.message === 'string' && /^HTTP 403\b/.test(source.message));
}

function isChatThreadConflictError(error: unknown): boolean {
    return error instanceof GraphQLResponseError && error.extensions?.classification === 'CONFLICT';
}

export function isToolApprovalConflictError(error: unknown): error is GraphQLResponseError {
    return error instanceof GraphQLResponseError && error.extensions?.classification === 'CONFLICT';
}

export function getOptimisticTurnMarker(message: ThreadMessageLike): string | undefined {
    const marker = message.metadata?.custom?.optimisticTurnMarker;

    return typeof marker === 'string' ? marker : undefined;
}

export function stampOptimisticTurnMarker(message: ThreadMessageLike, marker: string): ThreadMessageLike {
    return {
        ...message,
        metadata: {...message.metadata, custom: {...message.metadata?.custom, optimisticTurnMarker: marker}},
    };
}

export function removeOptimisticTurnMessages(marker: string): void {
    useAiHubStore.setState((state) => ({
        messages: state.messages.filter((message) => getOptimisticTurnMarker(message) !== marker),
    }));
}

function getMessageText(message: ThreadMessageLike): string {
    if (typeof message.content === 'string') {
        return message.content;
    }

    return message.content
        .filter((part): part is {text: string; type: 'text'} => part?.type === 'text')
        .map((part) => part.text)
        .join('\n');
}

export function getLastUserMessageText(messages: ThreadMessageLike[]): string {
    const lastUserMessage = messages.findLast((message) => message.role === 'user');

    return lastUserMessage ? getMessageText(lastUserMessage) : '';
}

export function findReloadedUserMessageIndex(messages: ThreadMessageLike[], parentId: string | null): number {
    const parentIndex = parentId == null ? -1 : messages.findIndex((message) => message.id === parentId);

    for (let index = parentIndex; index >= 0; index--) {
        if (messages[index].role === 'user') {
            return index;
        }
    }

    return -1;
}

interface BuildSubscriberDepsI {
    addMessage: (message: ThreadMessageLike) => void;
    appendToLastAssistantMessage: (text: string) => void;
    assistantMessageIndex?: number;
    chatId?: string;
    getLastUserMessage: () => string;
    onChatOpened?: (chat: {chatId: number; threadId: string}) => void;
    onRunStarted?: () => void;
    onTurnInFlight?: (threadId: string) => void;
    onAiAgentMutated?: () => void;
    onCodeResourceMutated?: () => void;
    onResourceMutated?: (toolCallName: string) => void;
    onWorkflowMutated?: () => void;
    runLifecycle?: {onSettle: () => void};
    turnAbortSignal?: AbortSignal;
}

export const hasLivePropertyOptionPicker = (
    messages: ThreadMessageLike[],
    componentName: unknown,
    propertyName: unknown
): boolean =>
    messages.slice(messages.findLastIndex((message) => message.role === 'user') + 1).some(
        (message) =>
            Array.isArray(message.content) &&
            message.content.some((part) => {
                const dataPart = part as {data?: Record<string, unknown>; type?: unknown};

                return (
                    dataPart.type === 'data-select-property-option' &&
                    dataPart.data?.componentName === componentName &&
                    dataPart.data?.propertyName === propertyName
                );
            })
    );

const AI_AGENT_MUTATING_TOOL_NAMES = new Set([
    'addAiAgentChannel',
    'addAiAgentElement',
    'createAiAgent',
    'deleteAiAgentChannel',
    'deleteAiAgentElement',
    'deleteProject',
    'publishProject',
    'updateAiAgent',
    'updateAiAgentElement',
]);

const EXECUTED_TOOL_APPROVAL_STATUSES = new Set<string>(['APPROVED', 'FAILED']);

const CODE_RESOURCE_MUTATING_TOOL_NAMES = new Set(['buildCodeWorkflow', 'buildCustomComponent']);

const TOOL_NAMES_SAVING_BEFORE_RESULT = new Set(['buildByteChefAppUi']);

const WORKFLOW_MUTATING_TOOL_NAMES = new Set([
    'buildWorkflow',
    'createProjectWorkflow',
    'deleteProject',
    'deleteWorkflow',
    'importWorkflow',
    'publishProject',
    'saveWorkflowNodeSampleOutput',
    'saveWorkflowTestConnection',
    'updateScriptComponentCode',
    'updateWorkflow',
]);

export function invalidateAiHubWorkflowQueries(queryClient: QueryClient): void {
    void queryClient.invalidateQueries({queryKey: WorkflowTestConfigurationKeys.workflowTestConfigurations});

    void queryClient.invalidateQueries({queryKey: WorkflowNodeOutputKeys.workflowNodeOutputs});
}

export function invalidateAiHubCodeResourceQueries(queryClient: QueryClient): void {
    const {openTabs} = aiHubTabsStore.getState();

    if (openTabs.some((tab) => tab.kind === 'codeWorkflow')) {
        void queryClient.invalidateQueries({queryKey: ['codeWorkflowSource']});
    }

    if (openTabs.some((tab) => tab.kind === 'customComponent')) {
        void queryClient.invalidateQueries({queryKey: ['customComponent']});
        void queryClient.invalidateQueries({queryKey: ['customComponentSource']});
        void queryClient.invalidateQueries({queryKey: ['customComponents']});
    }
}

export function invalidateAiHubDataTableQueries(queryClient: QueryClient): void {
    const hasOpenDataTableTab = aiHubTabsStore.getState().openTabs.some((tab) => tab.kind === 'dataTable');

    if (!hasOpenDataTableTab) {
        return;
    }

    for (const queryKey of DATA_TABLE_QUERY_KEYS) {
        void queryClient.invalidateQueries({queryKey});
    }
}

const parseToolResult = (content: string): {ok: true; value: unknown} | {ok: false} => {
    if (/^[[{]/.test(content.trimStart())) {
        const parsed = parseJson<unknown>(content, 'tool-result payload');

        return parsed === null ? {ok: false} : {ok: true, value: parsed};
    }

    try {
        const parsed: unknown = JSON.parse(content);

        return isParsedToolResultValue(parsed) ? {ok: true, value: parsed} : {ok: false};
    } catch {
        return {ok: false};
    }
};

const getRunningToolNamesSavingBeforeResult = (chatId?: string): string[] => {
    const runningToolNames = Object.values(aiChatToolCallStore.getState().toolCalls)
        .filter((toolCall) => isRunningToolCall(toolCall) && (chatId == null || toolCall.chatId === chatId))
        .map((toolCall) => toolCall.toolName);

    return [...new Set(runningToolNames)].filter((toolName) => TOOL_NAMES_SAVING_BEFORE_RESULT.has(toolName));
};

const terminateOrphanRunningToolCalls = (
    chatId: string | undefined,
    onResourceMutated?: (toolCallName: string) => void
): void => {
    if (chatId == null) {
        return;
    }

    const interruptedToolNames = getRunningToolNamesSavingBeforeResult(chatId);

    aiChatToolCallStore.getState().failRunningInChat(chatId, {reason: 'Run finished with no result event'}, 'aborted');

    interruptedToolNames.forEach((toolName) => onResourceMutated?.(toolName));
};

export const buildAiHubSubscriber = ({
    addMessage,
    appendToLastAssistantMessage,
    assistantMessageIndex = 0,
    chatId: subscriberChatId,
    getLastUserMessage,
    onAiAgentMutated,
    onChatOpened,
    onCodeResourceMutated,
    onResourceMutated,
    onRunStarted,
    onTurnInFlight,
    onWorkflowMutated,
    runLifecycle,
    turnAbortSignal,
}: BuildSubscriberDepsI): AgentSubscriber => {
    const toolCallNamesById = new Map<string, string>();
    const unrecoveredToolFailures = new Map<string, string>();

    let currentAssistantMessageIndex = assistantMessageIndex;
    let currentAssistantMessageId = useAiHubStore.getState().messages[assistantMessageIndex]?.id;
    let currentAssistantMessageHasOutput = false;
    let startsNewAssistantMessage = false;

    const subscriberTranscriptGeneration = useAiHubStore.getState().transcriptGeneration;

    const resolveCurrentAssistantMessageIndex = () => {
        const messageIndex =
            currentAssistantMessageId == null
                ? -1
                : useAiHubStore.getState().messages.findIndex((message) => message.id === currentAssistantMessageId);

        return messageIndex >= 0 ? messageIndex : currentAssistantMessageIndex;
    };

    const isStaleChat = () =>
        (subscriberChatId != null && useAiHubStore.getState().chatId !== subscriberChatId) ||
        useAiHubStore.getState().transcriptGeneration !== subscriberTranscriptGeneration;

    const resolveSubagentToolCallId = (progressEvent: SubagentProgressEventI): string | undefined => {
        const toolCallStore = aiChatToolCallStore.getState();

        if (progressEvent.toolCallId !== undefined) {
            const entry = toolCallStore.toolCalls[progressEvent.toolCallId];

            return entry?.status === 'running' && (subscriberChatId == null || entry.chatId === subscriberChatId)
                ? entry.toolCallId
                : undefined;
        }

        return toolCallStore.findRunningToolCallByName(progressEvent.subagentName, subscriberChatId)?.toolCallId;
    };

    const applySubagentProgress = (value: unknown) => {
        const progressEvent = toSubagentProgressEvent(value);

        if (progressEvent === null) {
            return;
        }

        const toolCallId = resolveSubagentToolCallId(progressEvent);

        if (toolCallId === undefined) {
            return;
        }

        const toolCallStore = aiChatToolCallStore.getState();

        if (progressEvent.phase === 'started') {
            toolCallStore.startProgress(toolCallId, progressEvent.text);
        } else if (progressEvent.phase === 'step') {
            toolCallStore.addProgress(toolCallId, progressEvent.text);
        } else {
            toolCallStore.finishProgress(toolCallId, progressEvent.phase);
        }
    };

    const recordToolFailure = (toolName: string, reason: string) => {
        unrecoveredToolFailures.delete(toolName);
        unrecoveredToolFailures.set(toolName, reason);
    };

    const surfaceUnrecoveredToolFailure = () => {
        const lastUnrecoveredToolFailure = Array.from(unrecoveredToolFailures).pop();

        unrecoveredToolFailures.clear();

        if (lastUnrecoveredToolFailure && !isStaleChat()) {
            aiChatRetryableErrorStore.getState().setError({
                errorMessage: lastUnrecoveredToolFailure[1],
                lastUserMessage: getLastUserMessage(),
                toolName: lastUnrecoveredToolFailure[0],
            });
        }
    };

    const openWorkflowTab = (toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenWorkflowTabResult(parseJson<unknown>(toolResultContent, 'openWorkflowTab result'));

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        aiHubTabsStore.getState().openWorkflowTab({
            name: parsed.name,
            projectId: parsed.projectId,
            projectWorkflowId: parsed.projectWorkflowId,
            workflowId: parsed.workflowId,
        });
    };

    const openAiAgentTab = (toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenAiAgentTabResult(parseJson<unknown>(toolResultContent, 'openAiAgentTab result'));

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        aiHubTabsStore.getState().openAiAgentTab({aiAgentId: parsed.aiAgentId, name: parsed.name});
    };

    const openCodeWorkflowTab = (toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenCodeWorkflowTabResult(
            parseJson<unknown>(toolResultContent, 'openCodeWorkflowTab result')
        );

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        aiHubTabsStore
            .getState()
            .openCodeWorkflowTab({language: parsed.language, name: parsed.name, projectId: parsed.projectId});
    };

    const openCustomComponentTab = (toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenCustomComponentTabResult(
            parseJson<unknown>(toolResultContent, 'openCustomComponentTab result')
        );

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        aiHubTabsStore
            .getState()
            .openCustomComponentTab({customComponentId: parsed.customComponentId, name: parsed.name});
    };

    const openResourceTab = (kind: AiHubResourceTabKindType, toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenResourceTabResult(
            parseJson<unknown>(toolResultContent, `${toolCallName} result`),
            AI_HUB_RESOURCES[kind].idArgument
        );

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        aiHubTabsStore.getState().openResourceTab({kind, name: parsed.name, resourceId: parsed.resourceId});
    };

    const openChat = (toolCallName: string, toolResultContent: string) => {
        const parsed = validateOpenChatTabResult(parseJson<unknown>(toolResultContent, `${toolCallName} result`));

        if (parsed === null) {
            console.warn(`[AiHub] ${toolCallName}: unparseable result`, toolResultContent);

            recordToolFailure(toolCallName, 'unparseable result');

            return;
        }

        if (!parsed.opened) {
            recordToolFailure(toolCallName, parsed.error);

            return;
        }

        if (onChatOpened) {
            onChatOpened({chatId: parsed.chatId, threadId: parsed.threadId});

            return;
        }

        useAiHubStore.setState({chatId: parsed.threadId, messages: []});

        aiHubChatsStore.getState().setCurrentChatId(parsed.chatId);
    };

    const addInteractiveDataPart = (toolCallId: string, toolCallName: string | undefined, content: string) => {
        const dataPart = toToolResultDataPart(toolCallName ?? '', content);

        if (!dataPart) {
            return;
        }

        if (!dataPart.ok) {
            aiChatToolCallStore.getState().completeToolCall(toolCallId, {error: dataPart.errorMessage}, true);

            recordToolFailure(dataPart.toolName, dataPart.errorMessage);

            return;
        }

        if (
            dataPart.type === 'data-select-property-option' &&
            hasLivePropertyOptionPicker(
                useAiHubStore.getState().messages,
                dataPart.data.componentName,
                dataPart.data.propertyName
            )
        ) {
            return;
        }

        addMessage({
            content: [{data: dataPart.data, type: dataPart.type as `data-${string}`}],
            role: 'assistant',
        });

        unrecoveredToolFailures.clear();

        if (dataPart.type === 'data-tool-approval-request' && subscriberChatId != null) {
            aiHubChatsStore.getState().setActivityState(subscriberChatId, 'paused');
        }
    };

    const addApprovalRequest = (value: unknown) => {
        const approvalRequestData = toApprovalRequestData(value);

        if (approvalRequestData === null) {
            console.warn('[AiHub] approval_request without a resume id', value);

            return;
        }

        const {resumeId} = approvalRequestData;
        const {messages} = useAiHubStore.getState();

        const cardShown = hasWorkflowApproval(messages, resumeId);

        if (cardShown && !getUndecidedWorkflowApprovalIds(messages).includes(resumeId)) {
            return;
        }

        if (!cardShown) {
            addMessage({content: [toApprovalRequestPart(approvalRequestData)], role: 'assistant'});
        }

        if (subscriberChatId != null) {
            aiHubChatsStore.getState().setActivityState(subscriberChatId, 'paused');
        }
    };

    const applySkills = (value: unknown) => {
        const appliedSkills = toAppliedSkills(value);

        if (appliedSkills === null) {
            console.warn('[AiHub] ai-hub-applied-skills without a skill list', value);

            return;
        }

        replaceLastUserMessageSkills(appliedSkills);
    };

    return {
        onCustomEvent: ({event}) => {
            if (isStaleChat()) {
                return;
            }

            if (event.name === AI_HUB_APPLIED_SKILLS_EVENT_NAME) {
                applySkills(event.value);

                return;
            }

            if (event.name === APPROVAL_REQUEST_EVENT_NAME) {
                addApprovalRequest(event.value);

                return;
            }

            if (event.name === SUBAGENT_PROGRESS_EVENT_NAME) {
                applySubagentProgress(event.value);

                return;
            }

            if (event.name !== ASK_WORKFLOW_QUESTION_EVENT_NAME) {
                return;
            }

            const questionData = toWorkflowQuestionData(event.value);

            if (questionData === null) {
                console.warn('[AiHub] ask-workflow-question without questions', event.value);

                return;
            }

            addMessage({content: [{data: questionData, type: 'data-ask-user-question'}], role: 'assistant'});

            if (questionData.awaitingAnswer && subscriberChatId != null) {
                aiHubChatsStore.getState().setActivityState(subscriberChatId, 'paused');
            }
        },
        onRunErrorEvent: ({event}) => {
            const userAborted = turnAbortSignal?.aborted === true;
            const turnInFlight = subscriberChatId != null && isTurnInFlightError(event as {message?: string});

            if (turnInFlight) {
                onTurnInFlight?.(subscriberChatId!);
            } else if (!userAborted && !isStaleChat()) {
                addMessage({
                    content: [
                        {data: toRunErrorData({code: event?.code, message: event?.message}), type: 'data-run-error'},
                    ],
                    role: 'assistant',
                });
            }

            unrecoveredToolFailures.clear();

            runLifecycle?.onSettle();

            terminateOrphanRunningToolCalls(subscriberChatId, onResourceMutated);

            if (subscriberChatId != null) {
                aiHubChatsStore.getState().clearActivityState(subscriberChatId);
            }
        },
        onRunFinishedEvent: () => {
            surfaceUnrecoveredToolFailure();

            runLifecycle?.onSettle();

            terminateOrphanRunningToolCalls(subscriberChatId, onResourceMutated);
        },
        onRunStartedEvent: () => {
            if (isStaleChat()) {
                return;
            }

            onRunStarted?.();
        },
        onTextMessageContentEvent: ({event, textMessageBuffer}) => {
            if (isStaleChat()) {
                return;
            }

            const text = textMessageBuffer + event.delta;

            if (startsNewAssistantMessage) {
                startsNewAssistantMessage = false;

                addMessage({content: text, role: 'assistant'});

                const {messages} = useAiHubStore.getState();

                currentAssistantMessageIndex = messages.length - 1;
                currentAssistantMessageId = messages[currentAssistantMessageIndex]?.id;
            } else {
                appendToLastAssistantMessage(text);
            }

            currentAssistantMessageHasOutput = true;

            unrecoveredToolFailures.clear();
        },
        onTextMessageStartEvent: () => {
            if (isStaleChat()) {
                return;
            }

            startsNewAssistantMessage = currentAssistantMessageHasOutput;
        },
        onToolCallEndEvent: ({event, toolCallArgs}) => {
            if (isStaleChat()) {
                return;
            }

            aiChatToolCallStore.getState().updateToolCallArgs(event.toolCallId, toolCallArgs ?? {});
        },
        onToolCallResultEvent: ({event}) => {
            if (isStaleChat()) {
                return;
            }

            const toolResultContent = contentToText(event.content);
            const toolCallName =
                toolCallNamesById.get(event.toolCallId) ??
                aiChatToolCallStore.getState().toolCalls[event.toolCallId]?.toolName;

            toolCallNamesById.delete(event.toolCallId);

            const parsedResult = parseToolResult(toolResultContent);
            const errorResult = parsedResult.ok ? (parsedResult.value as ToolCallErrorResultI | null) : null;
            const errorMessage =
                errorResult != null && typeof errorResult === 'object' && typeof errorResult.error === 'string'
                    ? errorResult.error
                    : null;

            aiChatToolCallStore
                .getState()
                .completeToolCall(
                    event.toolCallId,
                    parsedResult.ok ? parsedResult.value : toolResultContent,
                    errorMessage !== null
                );

            if (errorMessage !== null) {
                recordToolFailure(toolCallName ?? 'unknown', errorMessage);

                if (toolCallName !== undefined && TOOL_NAMES_SAVING_BEFORE_RESULT.has(toolCallName)) {
                    onResourceMutated?.(toolCallName);
                }

                return;
            }

            unrecoveredToolFailures.delete(toolCallName ?? 'unknown');

            if (toolCallName !== undefined && WORKFLOW_MUTATING_TOOL_NAMES.has(toolCallName)) {
                onWorkflowMutated?.();
            }

            if (toolCallName !== undefined && AI_AGENT_MUTATING_TOOL_NAMES.has(toolCallName)) {
                onAiAgentMutated?.();
            }

            if (toolCallName !== undefined && CODE_RESOURCE_MUTATING_TOOL_NAMES.has(toolCallName)) {
                onCodeResourceMutated?.();
            }

            if (toolCallName !== undefined) {
                onResourceMutated?.(toolCallName);
            }

            const openedResourceKind =
                toolCallName === undefined ? undefined : findResourceKindByOpenToolName(toolCallName);

            if (toolCallName !== undefined && openedResourceKind) {
                openResourceTab(openedResourceKind, toolCallName, toolResultContent);
            } else if (toolCallName === 'openWorkflowTab') {
                openWorkflowTab(toolCallName, toolResultContent);
            } else if (toolCallName === 'openAiAgentTab') {
                openAiAgentTab(toolCallName, toolResultContent);
            } else if (toolCallName === 'openCodeWorkflowTab') {
                openCodeWorkflowTab(toolCallName, toolResultContent);
            } else if (toolCallName === 'openCustomComponentTab') {
                openCustomComponentTab(toolCallName, toolResultContent);
            } else if (toolCallName === 'openWorkflowChatTab') {
                openChat(toolCallName, toolResultContent);
            } else {
                addInteractiveDataPart(event.toolCallId, toolCallName, toolResultContent);
            }
        },
        onToolCallStartEvent: ({event}) => {
            if (isStaleChat()) {
                return;
            }

            toolCallNamesById.set(event.toolCallId, event.toolCallName);

            aiChatToolCallStore
                .getState()
                .startToolCall(
                    event.toolCallId,
                    event.toolCallName,
                    resolveCurrentAssistantMessageIndex(),
                    subscriberChatId
                );

            currentAssistantMessageHasOutput = true;
        },
    };
};

interface AiHubStateToSendI {
    activeTab: {id: string; kind: AiHubTabKindType; name: string} | null;
    currentTabs: Array<{id: string; kind: AiHubTabKindType; name: string}>;
    environmentId: string;
    mode: string;
    parameters: Record<string, unknown>;
    selectedAppId?: string;
    selectedSkillIds: string[];
    source: string;
    userSelectedLlmModel?: string;
    userSelectedLlmProvider?: string;
    userSelectedReasoningEffort?: string;
    workspaceId: string;
}

export const buildContextResources = (): Array<{id: string; kind: AiHubTabKindType; name: string}> =>
    aiHubTabsStore
        .getState()
        .openTabs.filter(isTabInContext)
        .map((tab) => ({id: getTabResourceId(tab), kind: tab.kind, name: tab.name}));

export const buildStateToSend = ({
    mode,
    providerCatalog,
    selectedSkillIds = [],
    workspaceId,
}: {
    mode: MODE;
    providerCatalog: AiProviderCatalogQuery['aiProviderCatalog'] | undefined;
    selectedSkillIds?: string[];
    workspaceId: number | undefined;
}) => {
    const tabsState = aiHubTabsStore.getState();
    const chatsState = aiHubChatsStore.getState();

    const activeTab = tabsState.openTabs.find(
        (tab) => tab.id === tabsState.activeTabId && isTabVisibleToAgent(tab, tabsState.rightPanelOpen)
    );
    const chatLlmSelection =
        chatsState.currentChatId != null ? chatsState.chatLlmSelections[chatsState.currentChatId] : undefined;
    const llmSelection =
        chatLlmSelection?.provider != null && chatLlmSelection.model != null
            ? chatLlmSelection
            : isWorkspaceIdKnown(workspaceId)
              ? resolveRememberedModel(workspaceId, providerCatalog)
              : null;
    const reasoningEffort = resolveSelectedReasoningEffort(chatLlmSelection, llmSelection);

    const state: AiHubStateToSendI = {
        activeTab: activeTab ? {id: getTabResourceId(activeTab), kind: activeTab.kind, name: activeTab.name} : null,
        currentTabs: buildContextResources(),
        environmentId: String(environmentStore.getState().currentEnvironmentId ?? 0),
        mode,
        parameters: {},
        selectedSkillIds,
        source: AI_HUB_AGENT_ID,
        workspaceId: String(workspaceId ?? ''),
    };

    const activeAppId = getActiveAppId(tabsState);

    if (activeAppId && aiHubAppSelectionStore.getState().selections[activeAppId]) {
        state.selectedAppId = activeAppId;
    }

    if (llmSelection?.provider != null && llmSelection.model != null) {
        state.userSelectedLlmModel = llmSelection.model;
        state.userSelectedLlmProvider = llmSelection.provider;
    }

    if (reasoningEffort != null) {
        state.userSelectedReasoningEffort = reasoningEffort;
    }

    return state;
};

export const isCachedWorkflowChat = (queryClient: QueryClient, chatId: number): boolean => {
    const cachedChatLists = queryClient.getQueriesData<AiHubChatsQuery>({queryKey: AI_HUB_CHATS_QUERY_KEY});

    return cachedChatLists.some(
        ([, data]) =>
            data?.aiHubChats.some((chat) => Number(chat.id) === chatId && isWebhookBridgedChat(chat.kind)) === true
    );
};

const toolCallMatchKey = (toolName: string, args: unknown) => `${toolName}|${JSON.stringify(args ?? {})}`;

const withoutRestoredToolCalls = (
    messages: ThreadMessageLike[],
    toolCallEntries: ToolCallEntryI[]
): ToolCallEntryI[] => {
    const lastUserMessageIndex = messages.findLastIndex((message) => message.role === 'user');
    const restoredToolCallCounts = new Map<string, number>();

    for (const message of messages.slice(lastUserMessageIndex + 1)) {
        if (message.role !== 'assistant' || typeof message.content === 'string') {
            continue;
        }

        for (const part of message.content as ReadonlyArray<{args?: unknown; toolName?: unknown; type?: string}>) {
            if (part?.type === 'tool-call' && typeof part.toolName === 'string') {
                const key = toolCallMatchKey(part.toolName, part.args);

                restoredToolCallCounts.set(key, (restoredToolCallCounts.get(key) ?? 0) + 1);
            }
        }
    }

    if (restoredToolCallCounts.size === 0) {
        return toolCallEntries;
    }

    return toolCallEntries.filter((entry) => {
        if (entry.messageIndex <= lastUserMessageIndex) {
            return true;
        }

        const key = toolCallMatchKey(entry.toolName, entry.args);
        const restoredCount = restoredToolCallCounts.get(key) ?? 0;

        if (restoredCount === 0) {
            return true;
        }

        restoredToolCallCounts.set(key, restoredCount - 1);

        return false;
    });
};

export const projectMessagesWithToolCalls = (
    messages: ThreadMessageLike[],
    toolCallEntries: ToolCallEntryI[]
): ThreadMessageLike[] => {
    const sanitizedMessages = sanitizeAssistantMessages(messages);
    const liveToolCallEntries = withoutRestoredToolCalls(sanitizedMessages, toolCallEntries);

    if (liveToolCallEntries.length === 0) {
        return sanitizedMessages;
    }

    const callsByMessage = new Map<number, ToolCallEntryI[]>();

    for (const entry of liveToolCallEntries) {
        const entries = callsByMessage.get(entry.messageIndex) ?? [];

        entries.push(entry);

        callsByMessage.set(entry.messageIndex, entries);
    }

    for (const [messageIndex, entries] of callsByMessage) {
        const entriesByKey = new Map<string, ToolCallEntryI>();

        for (const entry of entries) {
            const key = `${entry.toolName}|${entry.args ? JSON.stringify(entry.args) : ''}`;
            const existing = entriesByKey.get(key);

            if (!existing || isRunningToolCall(existing)) {
                entriesByKey.set(key, entry);
            }
        }

        callsByMessage.set(messageIndex, Array.from(entriesByKey.values()));
    }

    return sanitizedMessages.map((message, index) => {
        const calls = callsByMessage.get(index);

        if (!calls || calls.length === 0 || message.role !== 'assistant') {
            return message;
        }

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const rawExistingParts: any[] =
            typeof message.content === 'string'
                ? message.content.length > 0
                    ? [{text: message.content, type: 'text'}]
                    : []
                : [...message.content];

        const existingParts = rawExistingParts.filter(
            (part) => part?.type !== 'tool-call' || (typeof part.toolCallId === 'string' && part.toolCallId.length > 0)
        );

        const existingToolCallIds = new Set(
            existingParts.filter((part) => part?.type === 'tool-call').map((part) => part.toolCallId as string)
        );

        const toolCallParts = calls
            .filter((call) => !existingToolCallIds.has(call.toolCallId))
            .map((call) => ({
                args: (call.args ?? {}) as Record<string, unknown>,
                argsText: call.args ? JSON.stringify(call.args) : '',
                isError: call.status === 'error',
                result: call.result,
                toolCallId: call.toolCallId,
                toolName: call.toolName,
                type: 'tool-call' as const,
            }));

        if (toolCallParts.length === 0) {
            return message;
        }

        return {...message, content: [...existingParts, ...toolCallParts]};
    });
};

const convertMessage = (message: ThreadMessageLike): ThreadMessageLike => message;

const isRequestTargetStillFocused = (threadId: string | undefined, workspaceId: number | undefined): boolean =>
    useAiHubStore.getState().chatId === threadId && useWorkspaceStore.getState().currentWorkspaceId === workspaceId;

const isAbortError = (error: unknown, signal: AbortSignal) =>
    (error instanceof DOMException && error.name === 'AbortError') ||
    (error instanceof Error && error.name === 'AbortError') ||
    signal.aborted;

export function AiHubRuntimeProvider({children}: Readonly<{children: ReactNode}>) {
    const analyticsRef = useRef<AnalyticsI | null>(null);
    const continuationDisposerRef = useRef<(() => void) | null>(null);
    const liveTurnRef = useRef<{runId: string; transcriptGeneration: number} | null>(null);
    const reattachedTranscriptGenerationRef = useRef<number | null>(null);
    const turnControllerRef = useRef<AbortController | null>(null);

    const {
        addMessage,
        appendToLastAssistantMessage,
        chatId,
        editUserMessage,
        messages,
        messagesLoading,
        mode,
        transcriptGeneration,
    } = useAiHubStore(
        useShallow((state) => ({
            addMessage: state.addMessage,
            appendToLastAssistantMessage: state.appendToLastAssistantMessage,
            chatId: state.chatId,
            editUserMessage: state.editUserMessage,
            messages: state.messages,
            messagesLoading: state.messagesLoading,
            mode: state.mode,
            transcriptGeneration: state.transcriptGeneration,
        }))
    );
    const isRunning = useAiHubRunStateStore((state) => isChatRunning(state, chatId));
    const toolCalls = useAiChatToolCallStore((state) => state.toolCalls);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const catalogEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const {data: providerCatalogData} = useAiProviderCatalogQuery(
        {environment: String(catalogEnvironmentId)},
        {enabled: catalogEnvironmentId >= 0}
    );
    const createChatMutation = useCreateAiHubChatMutation();
    const generateChatTitleMutation = useGenerateAiHubChatTitle();
    const recordReferencedArtifacts = useRecordReferencedArtifacts();
    const analytics = useAnalytics();
    const analyticsEnabled = useIsAnalyticsEnabled();

    const cancelAiHubRunMutation = useCancelAiHubRunMutation();
    const {mutateAsync: decideWorkflowApprovalMutateAsync} = useDecideAiHubWorkflowChatApprovalMutation();
    const resolveToolApprovalMutation = useResolveAiHubToolApprovalMutation();

    analyticsRef.current = analytics;
    const truncateChatMessagesMutation = useTruncateAiHubChatMessagesMutation();
    const updateChatMutation = useUpdateAiHubChatMutation();

    const handleAiAgentMutated = useCallback(() => {
        void refreshAgentAfterExternalChange(queryClient);
    }, [queryClient]);

    const handleCodeResourceMutated = useCallback(() => invalidateAiHubCodeResourceQueries(queryClient), [queryClient]);

    const handleResourceMutated = useCallback(
        (toolCallName: string) => invalidateAiHubResourceQueries(queryClient, toolCallName),
        [queryClient]
    );

    const handleWorkflowMutated = useCallback(() => invalidateAiHubWorkflowQueries(queryClient), [queryClient]);

    const handleApprovedToolExecuted = useCallback(
        (toolName: string) => {
            if (WORKFLOW_MUTATING_TOOL_NAMES.has(toolName)) {
                handleWorkflowMutated();
            }

            if (AI_AGENT_MUTATING_TOOL_NAMES.has(toolName)) {
                handleAiAgentMutated();
            }

            if (CODE_RESOURCE_MUTATING_TOOL_NAMES.has(toolName)) {
                handleCodeResourceMutated();
            }

            handleResourceMutated(toolName);
        },
        [handleAiAgentMutated, handleCodeResourceMutated, handleResourceMutated, handleWorkflowMutated]
    );

    const handleChatOpened = useCallback(
        (chat: {chatId: number; threadId: string}) => {
            void queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});

            const workspaceId = useWorkspaceStore.getState().currentWorkspaceId;

            if (!isWorkspaceIdKnown(workspaceId)) {
                useAiHubStore.setState({chatId: chat.threadId, messages: []});

                aiHubChatsStore.getState().setCurrentChatId(chat.chatId);

                return;
            }

            void showChat({id: chat.chatId, threadId: chat.threadId}, workspaceId, queryClient);
        },
        [queryClient]
    );

    const reloadEndedRunTranscript = useCallback(
        (threadId: string) => {
            const chatId = aiHubChatsStore.getState().currentChatId;
            const workspaceId = useWorkspaceStore.getState().currentWorkspaceId;

            if (chatId == null || useAiHubStore.getState().chatId !== threadId || !isWorkspaceIdKnown(workspaceId)) {
                return;
            }

            void showChat({id: chatId, threadId}, workspaceId, queryClient);
        },
        [queryClient]
    );

    const reloadFollowedChat = useCallback(
        async (threadId: string) => {
            const chatId = aiHubChatsStore.getState().currentChatId;
            const workspaceId = useWorkspaceStore.getState().currentWorkspaceId;

            if (chatId == null || !isWorkspaceIdKnown(workspaceId)) {
                return false;
            }

            return reloadChat({id: chatId, threadId}, workspaceId, queryClient);
        },
        [queryClient]
    );

    useFollowWorkflowChatRequests({onChanged: reloadFollowedChat});

    const attachToContinuation = useCallback(
        (threadId: string, {onNothingReceived, runId}: ContinuationAttachOptionsI) => {
            continuationDisposerRef.current?.();
            continuationDisposerRef.current = null;

            aiHubRunStateStore.getState().setChatRunning(threadId, true);

            const waitDeadline = Date.now() + RUN_HELD_ELSEWHERE_MAX_WAIT_MS;

            let detachRun: (() => void) | undefined;
            let detached = false;
            let heldElsewhere = false;
            let retryTimeout: ReturnType<typeof setTimeout> | undefined;

            const settleWithoutEvents = () => {
                aiHubRunStateStore.getState().setChatRunning(threadId, false);

                onNothingReceived();
            };

            const attach = () => {
                const subscriber = buildAiHubSubscriber({
                    addMessage,
                    appendToLastAssistantMessage,
                    assistantMessageIndex: useAiHubStore.getState().messages.length - 1,
                    chatId: threadId,
                    getLastUserMessage: () => getLastUserMessageText(useAiHubStore.getState().messages),
                    onAiAgentMutated: handleAiAgentMutated,
                    onCodeResourceMutated: handleCodeResourceMutated,
                    onResourceMutated: handleResourceMutated,
                    onWorkflowMutated: handleWorkflowMutated,
                    runLifecycle: {onSettle: () => aiHubRunStateStore.getState().setChatRunning(threadId, false)},
                });

                detachRun = attachToInFlightRun({
                    onClose: (eventsReceived) => {
                        if (!detached) {
                            terminateOrphanRunningToolCalls(threadId, handleResourceMutated);
                        }

                        if (eventsReceived) {
                            aiHubRunStateStore.getState().setChatRunning(threadId, false);

                            return;
                        }

                        settleWithoutEvents();

                        if (heldElsewhere && !detached) {
                            reloadEndedRunTranscript(threadId);
                        }
                    },
                    onHeldElsewhere: () => {
                        heldElsewhere = true;

                        if (detached) {
                            return;
                        }

                        if (Date.now() > waitDeadline) {
                            settleWithoutEvents();

                            return;
                        }

                        retryTimeout = setTimeout(attach, RUN_HELD_ELSEWHERE_RETRY_DELAY_MS);
                    },
                    runId,
                    subscriber,
                    threadId,
                });
            };

            attach();

            continuationDisposerRef.current = () => {
                detached = true;

                clearTimeout(retryTimeout);

                detachRun?.();
            };
        },
        [
            addMessage,
            appendToLastAssistantMessage,
            handleAiAgentMutated,
            handleCodeResourceMutated,
            handleResourceMutated,
            handleWorkflowMutated,
            reloadEndedRunTranscript,
        ]
    );

    const followContinuation = useCallback(
        (threadId: string, runId: string) => {
            aiHubRunStateStore.getState().setChatRunId(threadId, runId);

            const placeholderMessageId = generateMessageId();

            addMessage({content: '', id: placeholderMessageId, role: 'assistant'});

            attachToContinuation(threadId, {
                onNothingReceived: () => removeMessage(placeholderMessageId),
                runId,
            });
        },
        [addMessage, attachToContinuation]
    );

    const resolveToolApproval = useCallback(
        async ({approvalId, approved, reason}: RespondToToolApprovalOptions): Promise<void> => {
            const currentChatId = useAiHubStore.getState().chatId;

            if (currentChatId == null || currentWorkspaceId == null) {
                throw new Error('No active chat');
            }

            const toolName = findToolApprovalToolName(useAiHubStore.getState().messages, Number(approvalId));

            let result;

            try {
                result = await resolveToolApprovalMutation.mutateAsync({
                    approvalId,
                    approved,
                    comment: reason,
                    workspaceId: String(currentWorkspaceId),
                });
            } catch (error) {
                if (!isToolApprovalConflictError(error)) {
                    throw error;
                }

                const conflictResolution = toToolApprovalConflictResolution(error.message);

                aiHubChatsStore.getState().clearActivityState(currentChatId);

                if (toolName && EXECUTED_TOOL_APPROVAL_STATUSES.has(conflictResolution.status)) {
                    handleApprovedToolExecuted(toolName);
                }

                if (isRequestTargetStillFocused(currentChatId, currentWorkspaceId)) {
                    useAiHubStore.getState().markToolApprovalResolved(Number(approvalId), conflictResolution);
                }

                return;
            }

            aiHubChatsStore.getState().clearActivityState(currentChatId);

            const {approval, runId} = result.resolveAiHubToolApproval;

            if (toolName && EXECUTED_TOOL_APPROVAL_STATUSES.has(approval.status)) {
                handleApprovedToolExecuted(toolName);
            }

            if (!isRequestTargetStillFocused(currentChatId, currentWorkspaceId)) {
                return;
            }

            useAiHubStore.getState().markToolApprovalResolved(Number(approvalId), {
                executionError: approval.executionError,
                status: approval.status,
            });

            if (runId) {
                followContinuation(currentChatId, runId);
            }
        },
        [currentWorkspaceId, followContinuation, handleApprovedToolExecuted, resolveToolApprovalMutation]
    );

    const resolveWorkflowApproval = useCallback(
        async (resumeId: string, payload: Record<string, unknown>): Promise<void> => {
            const currentThreadId = useAiHubStore.getState().chatId;
            const currentChatId = aiHubChatsStore.getState().currentChatId;

            if (currentThreadId == null || currentChatId == null || currentWorkspaceId == null) {
                throw new Error('No active chat');
            }

            const {approved, ...decisionData} = payload;

            const deciding = typeof approved === 'boolean';

            const {decideAiHubWorkflowChatApproval: runId} = await retryWhileTurnInFlight(() =>
                decideWorkflowApprovalMutateAsync({
                    ...(deciding ? {approved} : {}),
                    data: deciding ? decisionData : payload,
                    id: String(currentChatId),
                    resumeId,
                    workspaceId: String(currentWorkspaceId),
                })
            ).catch((error: unknown) => {
                void queryClient.invalidateQueries({queryKey: AI_HUB_CLOSED_REQUESTS_QUERY_KEY});

                throw error;
            });

            aiHubChatsStore.getState().clearActivityState(currentThreadId);

            if (!isRequestTargetStillFocused(currentThreadId, currentWorkspaceId)) {
                return;
            }

            useAiHubStore
                .getState()
                .markWorkflowApprovalDecided(deciding ? {approved, resumeId} : {answered: true, resumeId});

            followContinuation(currentThreadId, runId);
        },
        [currentWorkspaceId, decideWorkflowApprovalMutateAsync, followContinuation, queryClient]
    );

    const approvalResolution = useMemo(() => ({resolveApproval: resolveWorkflowApproval}), [resolveWorkflowApproval]);

    const projectedMessages = useMemo(
        () => projectToolApprovalParts(projectMessagesWithToolCalls(messages, Object.values(toolCalls))),
        [messages, toolCalls]
    );

    const feedbackAdapters = useMemo(
        () => ({
            feedback: {
                submit: ({message, type}: {message: ThreadMessage; type: AiChatMessageFeedbackRatingType}) => {
                    if (analyticsEnabled) {
                        analyticsRef.current?.captureAiHubMessageFeedback(
                            useAiHubStore.getState().chatId,
                            message.id,
                            type
                        );
                    }
                },
            },
        }),
        [analyticsEnabled]
    );

    const agent = useMemo(
        () =>
            chatId
                ? new HttpAgent({
                      agentId: AI_HUB_AGENT_ID,
                      headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                      threadId: chatId,
                      url: `/api/platform/internal/ai/chat/${AI_HUB_AGENT_ID.toLowerCase()}`,
                  })
                : null,
        [chatId]
    );

    const startTurnController = () => {
        turnControllerRef.current?.abort();

        const turnController = new AbortController();

        turnControllerRef.current = turnController;

        return turnController;
    };

    const markChatRunning = (runId: string) => {
        aiHubRunStateStore.getState().setChatRunId(chatId, runId);
        aiHubRunStateStore.getState().setChatRunning(chatId, true);

        if (chatId != null) {
            aiHubChatsStore.getState().clearActivityState(chatId);
        }
    };

    const restoreComposer = (composerTextOnRollback: string, selectedSkillsOnRollback: AiHubSelectedSkillI[]) => {
        runtime.thread.composer.setText(composerTextOnRollback);

        aiHubComposerStore.getState().setSelectedSkills(selectedSkillsOnRollback);
    };

    const createTurnInFlightHandler = (
        optimisticTurnMarker: string,
        composerTextOnRollback: string | undefined,
        selectedSkillsOnRollback: AiHubSelectedSkillI[]
    ) => {
        let handled = false;

        const handleTurnInFlight = () => {
            if (handled) {
                return;
            }

            handled = true;

            aiHubRunStateStore.getState().setChatRunning(chatId, false);

            toast.info(TURN_IN_FLIGHT_MESSAGE);

            if (useAiHubStore.getState().chatId !== chatId) {
                return;
            }

            removeOptimisticTurnMessages(optimisticTurnMarker);

            if (composerTextOnRollback !== undefined) {
                restoreComposer(composerTextOnRollback, selectedSkillsOnRollback);
            }
        };

        return {handleTurnInFlight, wasHandled: () => handled};
    };

    const runTurn = async ({
        composerTextOnRollback,
        input,
        onFailure,
        optimisticTurnMarker,
        runId,
        selectedSkills,
    }: {
        composerTextOnRollback?: string;
        input: string;
        onFailure: (errorMessage: string) => void;
        optimisticTurnMarker: string;
        runId: string;
        selectedSkills: AiHubSelectedSkillI[];
    }): Promise<{turnForbidden: boolean; turnInFlight: boolean}> => {
        const turnTranscriptGeneration = useAiHubStore.getState().transcriptGeneration;
        const turnController = startTurnController();

        liveTurnRef.current = {runId, transcriptGeneration: turnTranscriptGeneration};

        const {handleTurnInFlight, wasHandled} = createTurnInFlightHandler(
            optimisticTurnMarker,
            composerTextOnRollback,
            selectedSkills
        );

        agent!.setState(
            buildStateToSend({
                mode,
                providerCatalog: providerCatalogData?.aiProviderCatalog,
                selectedSkillIds: selectedSkills.map((skill) => skill.id),
                workspaceId: currentWorkspaceId,
            })
        );

        const turnChatId = aiHubChatsStore.getState().currentChatId;

        if (
            turnChatId != null &&
            isWorkspaceIdKnown(currentWorkspaceId) &&
            !isCachedWorkflowChat(queryClient, turnChatId)
        ) {
            recordReferencedArtifacts(turnChatId, currentWorkspaceId);
        }

        aiHubTabsStore.getState().clearContext();

        addMessage(stampOptimisticTurnMarker({content: '', role: 'assistant'}, optimisticTurnMarker));

        const subscriber = buildAiHubSubscriber({
            addMessage,
            appendToLastAssistantMessage,
            assistantMessageIndex: useAiHubStore.getState().messages.length - 1,
            chatId,
            getLastUserMessage: () => input,
            onAiAgentMutated: handleAiAgentMutated,
            onChatOpened: handleChatOpened,
            onCodeResourceMutated: handleCodeResourceMutated,
            onResourceMutated: handleResourceMutated,
            onRunStarted: () => useAiHubStore.getState().markPendingToolApprovalsSuperseded(),
            onTurnInFlight: handleTurnInFlight,
            onWorkflowMutated: handleWorkflowMutated,
            runLifecycle: {onSettle: () => aiHubRunStateStore.getState().setChatRunning(chatId, false)},
            turnAbortSignal: turnController.signal,
        });

        let turnForbidden = false;

        try {
            await agent!.runAgent({abortController: turnController, runId}, subscriber);
        } catch (error) {
            if (isTurnInFlightError(error as {message?: string; payload?: unknown})) {
                handleTurnInFlight();
            } else if (isForbiddenTurnError(error as {message?: unknown; status?: unknown})) {
                turnForbidden = true;

                console.warn('AI Hub turn refused with 403:', error);

                if (chatId != null) {
                    aiHubChatsStore.getState().clearActivityState(chatId);
                }

                if (useAiHubStore.getState().chatId === chatId) {
                    addMessage({
                        content: [
                            {
                                data: toRunErrorData({code: RUN_ERROR_CODE_ACCESS_DENIED}),
                                type: 'data-run-error',
                            },
                        ],
                        role: 'assistant',
                    });
                }
            } else if (isChatNotFoundTurnError(error as {message?: unknown; payload?: unknown})) {
                turnForbidden = true;

                console.warn('AI Hub turn refused because the chat no longer exists:', error);

                if (chatId != null) {
                    aiHubChatsStore.getState().clearActivityState(chatId);
                }

                if (useAiHubStore.getState().chatId === chatId) {
                    addMessage({
                        content: [
                            {
                                data: toRunErrorData({code: RUN_ERROR_CODE_CHAT_NOT_FOUND}),
                                type: 'data-run-error',
                            },
                        ],
                        role: 'assistant',
                    });

                    if (composerTextOnRollback !== undefined) {
                        restoreComposer(composerTextOnRollback, selectedSkills);
                    }
                }
            } else if (!isAbortError(error, turnController.signal)) {
                const errorMessage = error instanceof Error ? error.message : String(error);

                console.error('AI Hub agent run failed:', error);

                const interruptedToolNames = getRunningToolNamesSavingBeforeResult();

                aiChatToolCallStore.getState().failAllRunning({error: errorMessage});

                interruptedToolNames.forEach(handleResourceMutated);

                if (
                    isRequestTargetStillFocused(chatId, currentWorkspaceId) &&
                    useAiHubStore.getState().transcriptGeneration === turnTranscriptGeneration
                ) {
                    onFailure(errorMessage);
                }
            }
        } finally {
            if (liveTurnRef.current?.runId === runId) {
                liveTurnRef.current = null;
            }

            aiHubRunStateStore.getState().setChatRunning(chatId, false);

            const persistedChatId = aiHubChatsStore.getState().currentChatId;

            if (persistedChatId != null && isWorkspaceIdKnown(currentWorkspaceId)) {
                void queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_ARTIFACTS_QUERY_KEY});
            }

            invalidateAiHubDataTableQueries(queryClient);
        }

        return {turnForbidden, turnInFlight: wasHandled()};
    };

    const onNew = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            throw new Error('Only text messages are supported');
        }

        const input = message.content[0].text;
        const selectedSkills = aiHubComposerStore.getState().selectedSkills;

        if (!isWorkspaceIdKnown(currentWorkspaceId)) {
            toast.info(WORKSPACE_NOT_READY_MESSAGE);

            restoreComposer(input, selectedSkills);

            return;
        }

        if (!agent) {
            const errorMessage = 'AI Hub is not ready: missing chat id.';

            toast.error(errorMessage);

            return;
        }

        aiChatRetryableErrorStore.getState().clearError();

        const runId = getRandomId();
        const optimisticTurnMarker = getRandomId();
        const userMessageId = generateMessageId();

        const referencedResources = [...buildContextResources(), ...toSkillResources(selectedSkills)];

        addMessage(
            stampOptimisticTurnMarker(
                {
                    content: input,
                    id: userMessageId,
                    role: 'user',
                    ...(referencedResources.length > 0 ? {metadata: {custom: {referencedResources}}} : {}),
                },
                optimisticTurnMarker
            )
        );

        markChatRunning(runId);

        aiHubComposerStore.getState().setSelectedSkills([]);

        if (aiHubChatsStore.getState().currentChatId == null) {
            let newChatId: number;

            try {
                const result = await createChatMutation.mutateAsync({
                    environment: environmentStore.getState().currentEnvironmentId ?? 0,
                    threadId: chatId!,
                    workspaceId: String(currentWorkspaceId),
                });

                newChatId = Number(result.createAiHubChat.id);
            } catch (error) {
                const errorMessage = error instanceof Error ? error.message : String(error);

                aiHubRunStateStore.getState().setChatRunning(chatId, false);

                if (!(error instanceof GraphQLResponseError) && !(error instanceof GraphQLHttpError)) {
                    toast.error(`Failed to start chat: ${errorMessage}`);
                }

                if (!isRequestTargetStillFocused(chatId, currentWorkspaceId)) {
                    return;
                }

                useAiHubStore.getState().resetMessages();

                if (isChatThreadConflictError(error)) {
                    useAiHubStore.getState().generateChatId();
                }

                restoreComposer(input, selectedSkills);

                return;
            }

            void queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});

            const focusedChatId = aiHubChatsStore.getState().currentChatId;

            if (
                !isRequestTargetStillFocused(chatId, currentWorkspaceId) ||
                (focusedChatId != null && focusedChatId !== newChatId)
            ) {
                aiHubRunStateStore.getState().setChatRunning(chatId, false);

                return;
            }

            aiHubChatsStore.getState().setCurrentChatId(newChatId);
            aiHubChatsStore.getState().consumeDraftLlmSelection(newChatId);
        }

        agent.addMessage({content: input, id: userMessageId, role: 'user'});

        const turnChatId = aiHubChatsStore.getState().currentChatId;

        const {turnForbidden, turnInFlight} = await runTurn({
            composerTextOnRollback: input,
            input,
            onFailure: (errorMessage) =>
                aiChatRetryableErrorStore
                    .getState()
                    .setError({errorMessage, lastUserMessage: input, toolName: 'aiHub'}),
            optimisticTurnMarker,
            runId,
            selectedSkills,
        });

        const stillOnTurnChat = useAiHubStore.getState().chatId === chatId;

        if (turnInFlight || turnForbidden || turnChatId == null || !stillOnTurnChat) {
            return;
        }

        updateChatMutation.mutate({
            input: {id: String(turnChatId), lastPreview: input.slice(0, 200), workspaceId: String(currentWorkspaceId)},
        });

        if (useAiHubStore.getState().messages.length >= 2 && !isCachedWorkflowChat(queryClient, turnChatId)) {
            generateChatTitleMutation.mutate({id: String(turnChatId), workspaceId: String(currentWorkspaceId)});
        }
    };

    const reRunAgentTurn = async (userMessage: {
        content: string;
        id: string;
        selectedSkills: AiHubSelectedSkillI[];
    }) => {
        if (!agent) {
            return;
        }

        const runId = getRandomId();

        aiChatRetryableErrorStore.getState().clearError();

        agent.setMessages([{content: userMessage.content, id: userMessage.id, role: 'user'}]);

        markChatRunning(runId);

        await runTurn({
            input: userMessage.content,
            onFailure: (errorMessage) => toast.error(`AI Hub failed: ${errorMessage}`),
            optimisticTurnMarker: getRandomId(),
            runId,
            selectedSkills: userMessage.selectedSkills,
        });
    };

    const truncateSavedChat = async ({
        keepMessage,
        messageIndex,
        messages,
        refusal,
    }: {
        keepMessage: boolean;
        messageIndex: number;
        messages: ThreadMessageLike[];
        refusal: string;
    }): Promise<boolean> => {
        const persistedChatId = aiHubChatsStore.getState().currentChatId;

        if (persistedChatId == null) {
            return true;
        }

        if (!isWorkspaceIdKnown(currentWorkspaceId)) {
            toast.info(WORKSPACE_NOT_READY_MESSAGE);

            return false;
        }

        const result = await truncateChatMessagesMutation.mutateAsync({
            id: String(persistedChatId),
            keepMessage,
            messageId: messages[messageIndex].id!,
            workspaceId: String(currentWorkspaceId),
        });

        if (result.truncateAiHubChatMessages != null) {
            return true;
        }

        const isLastUserMessage = messages.slice(messageIndex + 1).every((message) => message.role !== 'user');

        if (!isLastUserMessage) {
            toast.error(refusal);
        }

        return isLastUserMessage;
    };

    const dropToolCallsFrom = (fromMessageIndex: number) => {
        if (chatId != null) {
            aiChatToolCallStore.getState().removeFromMessageIndex(chatId, fromMessageIndex);
        }
    };

    const onEdit = async (message: AppendMessage) => {
        if (message.content[0]?.type !== 'text') {
            toast.error('Only text messages are supported');

            return;
        }

        if (!agent) {
            toast.error('AI Hub is not ready yet');

            return;
        }

        const currentMessages = useAiHubStore.getState().messages;
        const editedIndex = currentMessages.findIndex((storeMessage) => storeMessage.id === message.sourceId);

        if (editedIndex < 0 || currentMessages[editedIndex].role !== 'user') {
            toast.error('Could not resolve edited message');

            return;
        }

        const input = message.content[0].text;
        const transcriptGeneration = useAiHubStore.getState().transcriptGeneration;

        const truncated = await truncateSavedChat({
            keepMessage: false,
            messageIndex: editedIndex,
            messages: currentMessages,
            refusal: 'This message was not saved, so it cannot be edited.',
        });

        if (!truncated) {
            return;
        }

        if (useAiHubStore.getState().transcriptGeneration !== transcriptGeneration) {
            toast.error(EDIT_NOT_SENT_MESSAGE);

            return;
        }

        const editedMessageId = generateMessageId();

        dropToolCallsFrom(editedIndex);

        editUserMessage(editedIndex, input, editedMessageId);

        await reRunAgentTurn({
            content: input,
            id: editedMessageId,
            selectedSkills: getMessageSkills(currentMessages[editedIndex]),
        });
    };

    const onReload = async (parentId: string | null) => {
        if (!agent) {
            toast.error('AI Hub is not ready yet');

            return;
        }

        const currentMessages = useAiHubStore.getState().messages;
        const userMessageIndex = findReloadedUserMessageIndex(currentMessages, parentId);

        if (userMessageIndex < 0) {
            toast.error('Could not resolve message to refresh');

            return;
        }

        const userMessage = currentMessages[userMessageIndex];
        const transcriptGeneration = useAiHubStore.getState().transcriptGeneration;

        const truncated = await truncateSavedChat({
            keepMessage: true,
            messageIndex: userMessageIndex,
            messages: currentMessages,
            refusal: 'This message was not saved, so its reply cannot be refreshed.',
        });

        if (!truncated || useAiHubStore.getState().transcriptGeneration !== transcriptGeneration) {
            return;
        }

        dropToolCallsFrom(userMessageIndex + 1);

        useAiHubStore.setState({messages: currentMessages.slice(0, userMessageIndex + 1)});

        await reRunAgentTurn({
            content: getMessageText(userMessage),
            id: userMessage.id!,
            selectedSkills: getMessageSkills(userMessage),
        });
    };

    const onCancel = () => {
        const runId = chatId != null ? aiHubRunStateStore.getState().runIdByChat[chatId] : undefined;
        const currentChatId = aiHubChatsStore.getState().currentChatId;
        const interruptedToolNames = getRunningToolNamesSavingBeforeResult();

        const refreshInterruptedTools = () => interruptedToolNames.forEach(handleResourceMutated);

        turnControllerRef.current?.abort();
        turnControllerRef.current = null;

        continuationDisposerRef.current?.();
        continuationDisposerRef.current = null;

        aiChatToolCallStore.getState().failAllRunning({reason: 'Cancelled by user'}, 'aborted');

        if (chatId) {
            aiHubRunStateStore.getState().setChatRunning(chatId, false);
        }

        if (currentChatId != null && currentWorkspaceId != null) {
            cancelAiHubRunMutation.mutate(
                {
                    id: String(currentChatId),
                    runId,
                    workspaceId: String(currentWorkspaceId),
                },
                {onSettled: refreshInterruptedTools}
            );
        } else {
            refreshInterruptedTools();
        }

        return Promise.resolve();
    };

    const runtime = useExternalStoreRuntime({
        adapters: feedbackAdapters,
        convertMessage,
        isRunning,
        messages: projectedMessages,
        onCancel,
        onEdit,
        onNew,
        onReload,
        onRespondToToolApproval: resolveToolApproval,
        suggestions: AI_HUB_SUGGESTIONS,
    });

    useEffect(() => {
        const previousChatId = chatId;

        return () => {
            aiChatToolCallStore.getState().resetForChat(previousChatId);

            aiChatRetryableErrorStore.getState().clearError();
        };
    }, [chatId]);

    useEffect(() => {
        const runId = chatId == null ? undefined : aiHubRunStateStore.getState().runIdByChat[chatId];

        if (
            chatId == null ||
            !runId ||
            messagesLoading ||
            liveTurnRef.current?.transcriptGeneration === transcriptGeneration ||
            reattachedTranscriptGenerationRef.current === transcriptGeneration ||
            !isChatRunning(aiHubRunStateStore.getState(), chatId)
        ) {
            return;
        }

        reattachedTranscriptGenerationRef.current = transcriptGeneration;

        const placeholderMessageId = generateMessageId();

        addMessage({content: '', id: placeholderMessageId, role: 'assistant'});

        attachToContinuation(chatId, {
            onNothingReceived: () => removeMessage(placeholderMessageId),
            runId,
        });
    }, [addMessage, attachToContinuation, chatId, messagesLoading, transcriptGeneration]);

    useEffect(
        () =>
            aiHubChatsStore.subscribe((state, previousState) => {
                if (state.currentChatId !== previousState.currentChatId) {
                    aiHubComposerStore.getState().setSelectedSkills([]);
                }
            }),
        []
    );

    useEffect(() => {
        return () => {
            turnControllerRef.current?.abort();
            turnControllerRef.current = null;

            continuationDisposerRef.current?.();
            continuationDisposerRef.current = null;

            aiChatToolCallStore.getState().failAllRunning({reason: 'Page closed'}, 'aborted');
        };
    }, []);

    return (
        <AiChatIdContext.Provider value={chatId}>
            <ApprovalResolutionContext.Provider value={approvalResolution}>
                <AssistantRuntimeProvider runtime={runtime}>{children}</AssistantRuntimeProvider>
            </ApprovalResolutionContext.Provider>
        </AiChatIdContext.Provider>
    );
}
