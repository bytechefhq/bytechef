import {
    isAiAgentArtifactType,
    isCodeWorkflowArtifactType,
    isCustomComponentArtifactType,
    isWorkflowArtifactType,
    parseArtifactMetadata,
} from '@/ee/pages/automation/ai-hub/artifacts/artifactOpen';
import {
    AI_HUB_CHAT_ARTIFACTS_QUERY_KEY,
    AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
    AiHubChatArtifactI,
    AiHubChatI,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {getAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import {fetchAiHubChatStatus} from '@/ee/pages/automation/ai-hub/chats/aiHubChatStatusClient';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {toAuthorMetadata} from '@/ee/pages/automation/ai-hub/chats/messageAuthor';
import {
    ToolApprovalResolutionI,
    applyToolApprovalResolutions,
    hasPendingToolApproval,
    isToolApprovalRequestPart,
} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    INTERACTIVE_DATA_PART_TYPES,
    hasOpenCard,
    hasSameReplies,
    hasSameUserMessagesAndApprovals,
} from '@/ee/pages/automation/ai-hub/chats/transcriptComparison';
import {
    WORKFLOW_APPROVAL_DECISION_TOOL_NAME,
    WORKFLOW_APPROVAL_REQUEST_TOOL_NAME,
    type WorkflowApprovalDecisionI,
    applyWorkflowApprovalDecisions,
    hasOpenWorkflowApproval,
    toApprovalRequestData,
    toApprovalRequestPart,
    toWorkflowApprovalDecision,
} from '@/ee/pages/automation/ai-hub/chats/workflowApproval';
import {
    ARTIFACT_OPEN_TOOL_NAMES,
    isFailedArtifactOpen,
} from '@/ee/pages/automation/ai-hub/messages/AiHubToolCallRenderer';
import {parseReferencedResourcesJson} from '@/ee/pages/automation/ai-hub/messages/referencedResources';
import {AI_HUB_RESOURCES, findResourceKindByArtifactType} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {
    aiHubRunStateStore,
    hasLocalOperation,
    isChatRunning,
    isOwnRunId,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {isParsedToolResultValue} from '@/ee/pages/automation/ai-hub/runtime-providers/toolResultValue';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {parseJson, toToolResultDataPart} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {
    AiHubChatActiveRunIdDocument,
    AiHubChatActiveRunIdQuery,
    AiHubChatActiveRunIdQueryVariables,
    AiHubChatArtifactsByAiHubChatDocument,
    AiHubChatArtifactsByAiHubChatQuery,
    AiHubChatArtifactsByAiHubChatQueryVariables,
    AiHubChatMessagesDocument,
    AiHubChatMessagesQuery,
    AiHubChatMessagesQueryVariables,
    AiHubToolApprovalStatus,
    AiHubToolApprovalsDocument,
    AiHubToolApprovalsQuery,
    AiHubToolApprovalsQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {ThreadMessageLike} from '@assistant-ui/react';
import {QueryClient, useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {useNavigate} from 'react-router-dom';

type AiHubChatMessageType = AiHubChatMessagesQuery['aiHubChatMessages'][number];

type AiHubToolApprovalType = AiHubToolApprovalsQuery['aiHubToolApprovals'][number];

interface RestoredToolEventI {
    arguments?: string;
    id?: string;
    kind: string;
    name?: string;
    response?: string;
}

interface OpenToolCallI {
    args: Record<string, unknown>;
    toolName: string;
}

const ARTIFACT_OPEN_ID_ARGUMENTS: Record<string, string> = {
    openAiAgentTab: 'aiAgentId',
    openCodeWorkflowTab: 'projectId',
    openCustomComponentTab: 'customComponentId',
    openWorkflowTab: 'workflowId',
    ...Object.fromEntries(
        Object.values(AI_HUB_RESOURCES).map(({idArgument, openToolName}) => [openToolName, idArgument])
    ),
};

const PICK_PATTERN = /^User picked: (.+) \((ID|value): .*\)$/s;

const PICK_SUFFIX_DATA_PART_TYPES: Record<string, string> = {
    ID: 'data-select-connection',
    value: 'data-select-property-option',
};

const TOOL_APPROVAL_CONTINUATION_PATTERN = /^\[tool-approval #(\d+)[\s\]]/;

function parseRestoredToolEvents(toolEventsJson: string | null): RestoredToolEventI[] {
    if (!toolEventsJson) {
        return [];
    }

    try {
        const parsed = JSON.parse(toolEventsJson);

        return Array.isArray(parsed)
            ? parsed.filter((event): event is RestoredToolEventI => event != null && typeof event === 'object')
            : [];
    } catch {
        console.warn('[AiHubChats] Unparseable toolEventsJson, skipping tool-card restore for this row');

        return [];
    }
}

type RestoredPartType = Exclude<ThreadMessageLike['content'], string>[number];

function artifactOpenKey(toolName: string, args: Record<string, unknown> | undefined): string | null {
    const idArgument = ARTIFACT_OPEN_ID_ARGUMENTS[toolName];
    const id = idArgument ? args?.[idArgument] : undefined;

    if (id == null || id === '') {
        return null;
    }

    return `${toolName}|${String(id)}`;
}

function buildRestoredToolParts(
    events: RestoredToolEventI[],
    {
        allowInteractive,
        followingUserText,
        rowIndex,
    }: {allowInteractive: boolean; followingUserText: string | undefined; rowIndex: number}
): RestoredPartType[] {
    const resultsById = new Map<string, RestoredToolEventI>();

    for (const event of events) {
        if (event.kind === 'result' && event.id) {
            resultsById.set(event.id, event);
        }
    }

    const parts: RestoredPartType[] = [];

    const answeredPick = !allowInteractive && followingUserText ? readAnsweredPick(followingUserText) : undefined;
    const answeredPickers: Array<{data: object; position: number}> = [];

    events.forEach((event, eventIndex) => {
        if (event.kind !== 'call' || !event.name) {
            return;
        }

        const resultEvent = event.id ? resultsById.get(event.id) : undefined;

        if (event.name === WORKFLOW_APPROVAL_DECISION_TOOL_NAME) {
            return;
        }

        if (event.name === WORKFLOW_APPROVAL_REQUEST_TOOL_NAME) {
            const approvalRequestData = toApprovalRequestData(
                parseJson<unknown>(resultEvent?.response ?? '', 'workflow approval request')
            );

            if (approvalRequestData) {
                parts.push(toApprovalRequestPart(approvalRequestData) as RestoredPartType);
            }

            return;
        }

        let args: Record<string, unknown> | undefined;

        if (event.arguments) {
            try {
                const parsedArguments = JSON.parse(event.arguments);

                args =
                    parsedArguments != null && typeof parsedArguments === 'object'
                        ? (parsedArguments as Record<string, unknown>)
                        : undefined;
            } catch {
                args = undefined;
            }
        }

        if (ARTIFACT_OPEN_TOOL_NAMES.has(event.name) && artifactOpenKey(event.name, args) === null) {
            return;
        }

        let result: unknown;

        if (resultEvent?.response) {
            try {
                const parsedResult: unknown = JSON.parse(resultEvent.response);

                result = isParsedToolResultValue(parsedResult) ? parsedResult : resultEvent.response;
            } catch {
                result = resultEvent.response;
            }
        }

        parts.push({
            args: args ?? {},
            argsText: event.arguments ?? '',
            result,
            toolCallId: event.id || `restored-tool-${rowIndex}-${eventIndex}`,
            toolName: event.name,
            type: 'tool-call' as const,
        } as RestoredPartType);

        if (resultEvent?.response) {
            const dataPart = toToolResultDataPart(event.name, resultEvent.response);

            if (dataPart?.ok && (allowInteractive || !INTERACTIVE_DATA_PART_TYPES.has(dataPart.type))) {
                parts.push({data: dataPart.data, type: dataPart.type as `data-${string}`} as RestoredPartType);
            } else if (dataPart?.ok && dataPart.type === answeredPick?.dataPartType) {
                answeredPickers.push({data: dataPart.data, position: parts.length});
            }
        }
    });

    if (answeredPick && answeredPickers.length === 1) {
        const [{data, position}] = answeredPickers;

        parts.splice(position, 0, {
            data: {...data, pickedLabel: answeredPick.label},
            type: answeredPick.dataPartType as `data-${string}`,
        } as RestoredPartType);
    }

    return parts;
}

function readAnsweredPick(text: string): {dataPartType: string; label: string} | undefined {
    const match = PICK_PATTERN.exec(text);

    return match ? {dataPartType: PICK_SUFFIX_DATA_PART_TYPES[match[2]], label: match[1]} : undefined;
}

function readWorkflowApprovalDecisions(messages: AiHubChatMessageType[]): WorkflowApprovalDecisionI[] {
    return messages
        .flatMap((message) => parseRestoredToolEvents(message.toolEventsJson))
        .filter((event) => event.kind === 'result' && event.name === WORKFLOW_APPROVAL_DECISION_TOOL_NAME)
        .map((event) =>
            toWorkflowApprovalDecision(parseJson<unknown>(event.response ?? '', 'workflow approval decision'))
        )
        .filter((decision) => decision !== null);
}

function mapServerRoleToClient(role: string): 'user' | 'assistant' | 'system' | null {
    const normalized = role.toLowerCase();

    if (normalized === 'tool') {
        return null;
    }

    if (normalized === 'user' || normalized === 'assistant' || normalized === 'system') {
        return normalized;
    }

    console.warn(`[AiHubChats] Unknown message role from server: "${role}"`);

    return null;
}

function mapServerMessages(messages: AiHubChatMessageType[]): ThreadMessageLike[] {
    const lastUserRowIndex = messages.reduce(
        (lastIndex, message, index) => (mapServerRoleToClient(message.role) === 'user' ? index : lastIndex),
        -1
    );

    const followingUserTexts: Array<string | undefined> = new Array(messages.length);

    let nextUserText: string | undefined;

    for (let index = messages.length - 1; index >= 0; index--) {
        followingUserTexts[index] = nextUserText;

        if (mapServerRoleToClient(messages[index].role) === 'user') {
            nextUserText = messages[index].content;
        }
    }

    const mapped: ThreadMessageLike[] = [];

    messages.forEach((serverMessage, rowIndex) => {
        const clientRole = mapServerRoleToClient(serverMessage.role);

        if (clientRole === null) {
            return;
        }

        const createdAt = new Date(Number(serverMessage.timestamp));

        const toolParts = buildRestoredToolParts(parseRestoredToolEvents(serverMessage.toolEventsJson), {
            allowInteractive: rowIndex >= lastUserRowIndex,
            followingUserText: followingUserTexts[rowIndex],
            rowIndex,
        });

        if (clientRole !== 'assistant') {
            const referencedResources = parseReferencedResourcesJson(serverMessage.referencedResourcesJson);

            const customMetadata = {
                ...(referencedResources.length > 0 ? {referencedResources} : {}),
                ...(clientRole === 'user' ? toAuthorMetadata(serverMessage.author, serverMessage.systemMessage) : {}),
            };

            mapped.push({
                content: serverMessage.content,
                createdAt,
                id: serverMessage.id,
                role: clientRole,
                ...(Object.keys(customMetadata).length > 0 ? {metadata: {custom: customMetadata}} : {}),
            });

            if (toolParts.length > 0) {
                mapped.push({content: toolParts, createdAt, id: `${serverMessage.id}-tools`, role: 'assistant'});
            }

            return;
        }

        if (toolParts.length === 0) {
            mapped.push({content: serverMessage.content, createdAt, id: serverMessage.id, role: clientRole});

            return;
        }

        const parts: RestoredPartType[] = [];

        if (serverMessage.content && serverMessage.content.trim()) {
            parts.push({text: serverMessage.content, type: 'text' as const});
        }

        parts.push(...toolParts);

        mapped.push({content: parts, createdAt, id: serverMessage.id, role: 'assistant'} as ThreadMessageLike);
    });

    return applyWorkflowApprovalDecisions(mapped, readWorkflowApprovalDecisions(messages));
}

function readContinuationApprovalId(message: ThreadMessageLike): number | undefined {
    if (message.role !== 'user') {
        return undefined;
    }

    const text =
        typeof message.content === 'string'
            ? message.content
            : message.content.map((part) => (part.type === 'text' && 'text' in part ? part.text : '')).join('');

    const match = TOOL_APPROVAL_CONTINUATION_PATTERN.exec(text);

    return match ? Number(match[1]) : undefined;
}

function collectToolApprovalCardIds(messages: ThreadMessageLike[]): Set<number> {
    const approvalIds = new Set<number>();

    for (const message of messages) {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            continue;
        }

        for (const part of message.content) {
            if (isToolApprovalRequestPart(part) && typeof part.data.approvalId === 'number') {
                approvalIds.add(part.data.approvalId);
            }
        }
    }

    return approvalIds;
}

function parseApprovalArguments(argumentsJson: string): Record<string, unknown> {
    try {
        const parsedArguments = JSON.parse(argumentsJson);

        return parsedArguments != null && typeof parsedArguments === 'object'
            ? (parsedArguments as Record<string, unknown>)
            : {};
    } catch {
        return {};
    }
}

function toToolApprovalCardMessage(approval: AiHubToolApprovalType): ThreadMessageLike {
    return {
        content: [
            {
                data: {
                    approvalId: Number(approval.id),
                    arguments: parseApprovalArguments(approval.arguments),
                    awaitingApproval: true,
                    componentName: approval.componentName,
                    kind: 'tool-approval-request',
                    toolName: approval.toolName,
                },
                type: 'data-tool-approval-request',
            },
        ],
        id: `tool-approval-${approval.id}`,
        role: 'assistant',
    } as ThreadMessageLike;
}

function withLapsedExpiry(approval: AiHubToolApprovalType, now: number): AiHubToolApprovalType {
    if (
        approval.status !== AiHubToolApprovalStatus.Pending ||
        approval.expiresAt == null ||
        Number(approval.expiresAt) > now
    ) {
        return approval;
    }

    return {...approval, status: AiHubToolApprovalStatus.Expired};
}

function restoreToolApprovalCards(
    messages: ThreadMessageLike[],
    approvalsById: Map<number, AiHubToolApprovalType>
): ThreadMessageLike[] {
    if (approvalsById.size === 0) {
        return messages;
    }

    const cardApprovalIds = collectToolApprovalCardIds(messages);
    const restored: ThreadMessageLike[] = [];

    for (const message of messages) {
        const continuationApprovalId = readContinuationApprovalId(message);
        const approval = continuationApprovalId != null ? approvalsById.get(continuationApprovalId) : undefined;

        if (!approval) {
            restored.push(message);

            continue;
        }

        if (!cardApprovalIds.has(continuationApprovalId!)) {
            restored.push(toToolApprovalCardMessage(approval));

            cardApprovalIds.add(continuationApprovalId!);
        }
    }

    for (const [approvalId, approval] of approvalsById) {
        if (approval.status === AiHubToolApprovalStatus.Pending && !cardApprovalIds.has(approvalId)) {
            restored.push(toToolApprovalCardMessage(approval));
        }
    }

    return restored;
}

function artifactToOpenToolCall(artifact: AiHubChatArtifactI): OpenToolCallI | null {
    if (isAiAgentArtifactType(artifact.type)) {
        return {args: {aiAgentId: artifact.artifactId, name: artifact.artifactName}, toolName: 'openAiAgentTab'};
    }

    if (isCustomComponentArtifactType(artifact.type)) {
        return {
            args: {customComponentId: artifact.artifactId, name: artifact.artifactName},
            toolName: 'openCustomComponentTab',
        };
    }

    if (isCodeWorkflowArtifactType(artifact.type)) {
        return {args: {name: artifact.artifactName, projectId: artifact.artifactId}, toolName: 'openCodeWorkflowTab'};
    }

    const resourceKind = findResourceKindByArtifactType(artifact.type);

    if (resourceKind) {
        const {idArgument, openToolName} = AI_HUB_RESOURCES[resourceKind];

        return {
            args: {[idArgument]: artifact.artifactId, name: artifact.artifactName},
            toolName: openToolName,
        };
    }

    if (!isWorkflowArtifactType(artifact.type)) {
        return null;
    }

    const metadata = parseArtifactMetadata(artifact.metadataJson);

    return {
        args: {
            name: artifact.artifactName,
            projectId: metadata['projectId'],
            projectWorkflowId: Number(metadata['projectWorkflowId'] ?? 0),
            workflowId: artifact.artifactId,
        },
        toolName: 'openWorkflowTab',
    };
}

function isArtifactOpenPart(
    part: RestoredPartType
): part is RestoredPartType & {args: Record<string, unknown>; toolName: string; type: 'tool-call'} {
    return part.type === 'tool-call' && ARTIFACT_OPEN_TOOL_NAMES.has(part.toolName);
}

function linkRestoredArtifactCards(
    messages: ThreadMessageLike[],
    artifacts: AiHubChatArtifactI[]
): {messages: ThreadMessageLike[]; restoredKeys: Set<string>} {
    const artifactNamesByKey = new Map<string, string>();

    for (const artifact of artifacts) {
        const openCall = artifactToOpenToolCall(artifact);
        const key = openCall ? artifactOpenKey(openCall.toolName, openCall.args) : null;

        if (key) {
            artifactNamesByKey.set(key, artifact.artifactName);
        }
    }

    const restoredKeys = new Set<string>();

    const linkedMessages = messages.map((message) => {
        if (message.role !== 'assistant' || !Array.isArray(message.content)) {
            return message;
        }

        let changed = false;

        const content = message.content.map((part) => {
            if (!isArtifactOpenPart(part)) {
                return part;
            }

            const key = artifactOpenKey(part.toolName, part.args);

            if (key === null) {
                return part;
            }

            if (isFailedArtifactOpen({result: part.result, toolName: part.toolName})) {
                return part;
            }

            restoredKeys.add(key);

            const currentName = artifactNamesByKey.get(key);

            if (currentName === undefined || currentName === part.args.name) {
                return part;
            }

            changed = true;

            return {...part, args: {...part.args, name: currentName}};
        });

        return changed ? ({...message, content} as ThreadMessageLike) : message;
    });

    return {messages: linkedMessages, restoredKeys};
}

function toContentParts(content: ThreadMessageLike['content']): RestoredPartType[] {
    if (typeof content !== 'string') {
        return [...content];
    }

    return content.trim() ? [{text: content, type: 'text' as const}] : [];
}

function placeArtifactLinkCards(
    transcript: ThreadMessageLike[],
    serverMessages: AiHubChatMessageType[],
    artifacts: AiHubChatArtifactI[],
    restoredKeys: Set<string>
): ThreadMessageLike[] {
    const seen = new Set<string>();

    const cards = artifacts
        .map((artifact) => ({artifact, openCall: artifactToOpenToolCall(artifact)}))
        .filter((entry): entry is {artifact: AiHubChatArtifactI; openCall: OpenToolCallI} => entry.openCall !== null)
        .filter(({openCall}) => {
            const openKey = artifactOpenKey(openCall.toolName, openCall.args);

            if (openKey !== null && restoredKeys.has(openKey)) {
                return false;
            }

            const key = `${openCall.toolName}|${JSON.stringify(openCall.args)}`;

            if (seen.has(key)) {
                return false;
            }

            seen.add(key);

            return true;
        })
        .map(({artifact, openCall}) => ({
            createdAt: artifact.createdAt ?? Number.POSITIVE_INFINITY,
            part: {
                args: openCall.args,
                argsText: JSON.stringify(openCall.args),
                result: {opened: true},
                toolCallId: `rehydrated-artifact-${artifact.id}`,
                toolName: openCall.toolName,
                type: 'tool-call' as const,
            } as RestoredPartType,
        }));

    if (cards.length === 0) {
        return transcript;
    }

    const userMessages = serverMessages
        .filter((serverMessage) => mapServerRoleToClient(serverMessage.role) === 'user')
        .map((serverMessage) => ({id: serverMessage.id, timestamp: Number(serverMessage.timestamp)}));

    const partsByInsertionIndex = new Map<number, RestoredPartType[]>();

    for (const {createdAt, part} of cards) {
        const nextUserMessage = userMessages.find((userMessage) => userMessage.timestamp > createdAt);
        const nextUserMessageIndex = nextUserMessage
            ? transcript.findIndex((message) => message.id === nextUserMessage.id)
            : -1;
        const insertionIndex = nextUserMessageIndex < 0 ? transcript.length : nextUserMessageIndex;

        partsByInsertionIndex.set(insertionIndex, [...(partsByInsertionIndex.get(insertionIndex) ?? []), part]);
    }

    const placed = [...transcript];

    const insertionIndexes = [...partsByInsertionIndex.keys()].sort((first, second) => second - first);

    for (const insertionIndex of insertionIndexes) {
        const parts = partsByInsertionIndex.get(insertionIndex) ?? [];
        const previousMessage = placed[insertionIndex - 1];

        if (previousMessage?.role === 'assistant') {
            placed[insertionIndex - 1] = {
                ...previousMessage,
                content: [...toContentParts(previousMessage.content), ...parts],
            } as ThreadMessageLike;
        } else {
            const id =
                insertionIndex === transcript.length
                    ? 'artifact-links'
                    : `artifact-links-${transcript[insertionIndex].id ?? insertionIndex}`;

            placed.splice(insertionIndex, 0, {content: parts, id, role: 'assistant'} as ThreadMessageLike);
        }
    }

    return placed;
}

async function loadChatTranscript({
    chatId,
    queryClient,
    workspaceId,
}: {
    chatId: number;
    queryClient: QueryClient;
    workspaceId: number;
}): Promise<ThreadMessageLike[]> {
    const variables = {id: String(chatId), workspaceId: String(workspaceId)};

    const [messagesData, artifactsData, toolApprovals] = await Promise.all([
        fetcher<AiHubChatMessagesQuery, AiHubChatMessagesQueryVariables>(AiHubChatMessagesDocument, variables)(),
        queryClient.query({
            queryFn: fetcher<AiHubChatArtifactsByAiHubChatQuery, AiHubChatArtifactsByAiHubChatQueryVariables>(
                AiHubChatArtifactsByAiHubChatDocument,
                variables
            ),
            queryKey: [...AI_HUB_CHAT_ARTIFACTS_QUERY_KEY, variables],
            staleTime: AI_HUB_CHAT_ARTIFACTS_STALE_TIME,
        }),
        fetcher<AiHubToolApprovalsQuery, AiHubToolApprovalsQueryVariables>(AiHubToolApprovalsDocument, {
            chatId: String(chatId),
            workspaceId: String(workspaceId),
        })().then((data) => data.aiHubToolApprovals),
    ]);

    const messages = messagesData.aiHubChatMessages;
    const artifacts: AiHubChatArtifactI[] = artifactsData.aiHubChatArtifactsByAiHubChat;
    const now = Date.now();

    const toolApprovalsById = new Map(
        toolApprovals.map((approval) => [Number(approval.id), withLapsedExpiry(approval, now)] as const)
    );

    const resolutionsById = new Map<number, ToolApprovalResolutionI>(
        [...toolApprovalsById].map(([approvalId, approval]) => [
            approvalId,
            {
                executionError: approval.executionError,
                resolvedBy: approval.decidedByUserId != null ? String(approval.decidedByUserId) : undefined,
                status: approval.status,
            },
        ])
    );

    const {messages: linkedMessages, restoredKeys} = linkRestoredArtifactCards(
        applyToolApprovalResolutions(
            restoreToolApprovalCards(mapServerMessages(messages), toolApprovalsById),
            resolutionsById
        ),
        artifacts
    );

    return placeArtifactLinkCards(linkedMessages, messages, artifacts, restoredKeys);
}

async function fetchActiveRunId(chatId: number, workspaceId: number): Promise<string | null> {
    try {
        const data = await fetcher<AiHubChatActiveRunIdQuery, AiHubChatActiveRunIdQueryVariables>(
            AiHubChatActiveRunIdDocument,
            {id: String(chatId), workspaceId: String(workspaceId)}
        )();

        return data.aiHubChatActiveRunId;
    } catch {
        return null;
    }
}

async function recordOwnRun(threadId: string, activeRunId: string): Promise<void> {
    if (isOwnRunId(aiHubRunStateStore.getState(), threadId, activeRunId)) {
        return;
    }

    try {
        const chatStatus = await fetchAiHubChatStatus(threadId);

        if (
            chatStatus?.activeRunId === activeRunId &&
            chatStatus.activeRunUserId != null &&
            chatStatus.activeRunUserId === authenticationStore.getState().account?.id
        ) {
            aiHubRunStateStore.getState().setOwnChatRunId(threadId, activeRunId);
        }
    } catch {
        console.warn('[AiHubChats] Could not read who started the active run');
    }
}

export async function showChat(
    chat: Pick<AiHubChatI, 'id' | 'threadId'>,
    workspaceId: number,
    queryClient: QueryClient,
    onFocused?: () => void
): Promise<boolean> {
    aiHubStore.setState((state) => ({
        chatId: chat.threadId,
        messages: [],
        messagesLoading: true,
        transcriptGeneration: state.transcriptGeneration + 1,
    }));

    aiHubChatsStore.getState().setCurrentChatId(chat.id);

    onFocused?.();

    try {
        const [loadedMessages, activeRunId] = await Promise.all([
            loadChatTranscript({chatId: chat.id, queryClient, workspaceId}),
            fetchActiveRunId(chat.id, workspaceId),
        ]);

        if (activeRunId) {
            await recordOwnRun(chat.threadId, activeRunId);
        }

        if (aiHubStore.getState().chatId === chat.threadId) {
            if (activeRunId) {
                const aiHubRunState = aiHubRunStateStore.getState();

                aiHubRunState.setChatRunId(chat.threadId, activeRunId);
                aiHubRunState.setChatRunning(chat.threadId, true);
            } else if (hasPendingToolApproval(loadedMessages) || hasOpenWorkflowApproval(loadedMessages, Date.now())) {
                aiHubChatsStore.getState().setActivityState(chat.threadId, 'paused');
            }

            aiHubStore.setState((state) => ({
                messages: [...loadedMessages, ...state.messages],
                messagesLoading: false,
            }));

            aiChatToolCallStore.getState().shiftMessageIndexes(chat.threadId, loadedMessages.length);
        }

        return true;
    } catch {
        if (aiHubStore.getState().chatId === chat.threadId) {
            aiHubStore.setState({messagesLoading: false});
        }

        return false;
    }
}

function findTrailingRunError(messages: ThreadMessageLike[]): ThreadMessageLike | undefined {
    const lastMessage = messages.at(-1);

    return lastMessage?.role === 'assistant' &&
        Array.isArray(lastMessage.content) &&
        lastMessage.content.some((part) => part.type === 'data-run-error')
        ? lastMessage
        : undefined;
}

function findLastUserMessageId(messages: ThreadMessageLike[]): string | undefined {
    return messages.findLast((message) => message.role === 'user')?.id;
}

export type ChatRefreshResultType = 'failed' | 'postponed' | 'refreshed' | 'unchanged';

export async function refreshChat({
    activeRunId,
    chat,
    ownRunEnded = false,
    queryClient,
    workspaceId,
}: {
    activeRunId?: string | null;
    chat: Pick<AiHubChatI, 'id' | 'threadId'>;
    ownRunEnded?: boolean;
    queryClient: QueryClient;
    workspaceId: number;
}): Promise<ChatRefreshResultType> {
    const {transcriptGeneration} = aiHubStore.getState();

    let loadedMessages: ThreadMessageLike[];

    try {
        await queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_ARTIFACTS_QUERY_KEY, refetchType: 'none'});

        loadedMessages = await loadChatTranscript({chatId: chat.id, queryClient, workspaceId});
    } catch {
        return 'failed';
    }

    const aiHubState = aiHubStore.getState();
    const aiHubRunState = aiHubRunStateStore.getState();

    if (
        aiHubState.chatId !== chat.threadId ||
        aiHubState.transcriptGeneration !== transcriptGeneration ||
        hasLocalOperation(aiHubRunState, chat.threadId) ||
        isChatRunning(aiHubRunState, chat.threadId)
    ) {
        return 'failed';
    }

    if (!activeRunId && hasSameUserMessagesAndApprovals(aiHubState.messages, loadedMessages)) {
        if (ownRunEnded && hasSameReplies(aiHubState.messages, loadedMessages)) {
            return 'unchanged';
        }

        if (getAiHubChatAccess().canParticipate && hasOpenCard(aiHubState.messages) && hasOpenCard(loadedMessages)) {
            return 'postponed';
        }
    }

    if (activeRunId) {
        aiHubRunState.setChatRunId(chat.threadId, activeRunId);
        aiHubRunState.setChatRunning(chat.threadId, true);
        aiHubChatsStore.getState().clearActivityState(chat.threadId);
    } else if (hasPendingToolApproval(loadedMessages)) {
        aiHubChatsStore.getState().setActivityState(chat.threadId, 'paused');
    } else {
        aiHubChatsStore.getState().clearActivityState(chat.threadId);
    }

    const runError = findTrailingRunError(aiHubState.messages);
    const keepsRunError =
        runError !== undefined &&
        findLastUserMessageId(aiHubState.messages) === findLastUserMessageId(loadedMessages) &&
        findTrailingRunError(loadedMessages) === undefined;

    aiChatRetryableErrorStore.getState().clearError();
    aiChatToolCallStore.getState().resetForChat(chat.threadId);

    aiHubStore.setState({
        messages: keepsRunError ? [...loadedMessages, runError] : loadedMessages,
        transcriptGeneration: transcriptGeneration + 1,
    });

    return 'refreshed';
}

export function useSwitchChat() {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    return useCallback(
        async (chat: AiHubChatI): Promise<boolean> => {
            if (!isWorkspaceIdKnown(currentWorkspaceId)) {
                return false;
            }

            if (
                aiHubStore.getState().chatId === chat.threadId &&
                aiHubChatsStore.getState().currentChatId === chat.id
            ) {
                return true;
            }

            if (chat.isOwner) {
                aiHubChatsStore.getState().setOwnChatId(chat.id);
            } else {
                aiHubChatsStore.getState().setSharedChat(chat);
            }

            return showChat(chat, currentWorkspaceId, queryClient, () =>
                navigate(`/automation/ai-hub/chats/${chat.id}`)
            );
        },
        [currentWorkspaceId, navigate, queryClient]
    );
}
