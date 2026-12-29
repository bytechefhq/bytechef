import {ToolFallbackArgs, ToolFallbackResult} from '@/components/assistant-ui/tool-fallback';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {openCodeWorkflowArtifactTab} from '@/ee/pages/automation/ai-hub/artifacts/artifactOpen';
import {isToolApprovalArtifact} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import AiHubSubagentProgress from '@/ee/pages/automation/ai-hub/messages/AiHubSubagentProgress';
import AiHubToolApprovalCard from '@/ee/pages/automation/ai-hub/messages/AiHubToolApprovalCard';
import {AI_HUB_RESOURCES, findResourceKindByOpenToolName} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {ToolCallEntryI, useAiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {type ToolCallMessagePartProps, useAuiState} from '@assistant-ui/react';
import {
    AlertCircleIcon,
    BlocksIcon,
    BotIcon,
    CheckCircle2Icon,
    ChevronDownIcon,
    ChevronRightIcon,
    CodeIcon,
    Loader2Icon,
    WorkflowIcon,
} from 'lucide-react';
import {ComponentType, PropsWithChildren, createContext, useContext, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface StatusIconProps {
    className?: string;
    status: ToolCallEntryI['status'];
}

const StatusIcon = ({className, status}: StatusIconProps) => {
    if (status === 'running') {
        return <Loader2Icon className={twMerge('size-4 animate-spin text-muted-foreground', className)} />;
    }

    if (status === 'error') {
        return <AlertCircleIcon className={twMerge('size-4 text-content-destructive-primary', className)} />;
    }

    return <CheckCircle2Icon className={twMerge('size-4 text-content-success-primary', className)} />;
};

const truncate = (value: string, maxLength: number): string => {
    if (value.length <= maxLength) {
        return value;
    }

    return `${value.slice(0, maxLength).trimEnd()}…`;
};

const summarizeArgs = (args: Record<string, unknown> | undefined): string => {
    if (!args) {
        return '';
    }

    const entries = Object.entries(args);

    if (entries.length === 0) {
        return '';
    }

    const summary = entries
        .map(([key, value]) => {
            const stringValue = typeof value === 'string' ? value : JSON.stringify(value);

            return `${key}: ${truncate(stringValue ?? '', 40)}`;
        })
        .join(', ');

    return truncate(summary, 80);
};

const ARTIFACT_OPEN_META: Record<string, {icon: ComponentType<{className?: string}>; kind: string}> = {
    openAiAgentTab: {icon: BotIcon, kind: 'AI Agent'},
    openCodeWorkflowTab: {icon: CodeIcon, kind: 'Code Workflow'},
    openCustomComponentTab: {icon: BlocksIcon, kind: 'Custom Component'},
    openWorkflowTab: {icon: WorkflowIcon, kind: 'Workflow'},
    ...Object.fromEntries(
        Object.values(AI_HUB_RESOURCES).map(({icon, label, openToolName}) => [openToolName, {icon, kind: label}])
    ),
};

interface ArtifactOpenCallI {
    isError?: boolean;
    result?: unknown;
    toolName: string;
}

export const isFailedArtifactOpen = ({isError, result, toolName}: ArtifactOpenCallI): boolean => {
    if (!ARTIFACT_OPEN_META[toolName]) {
        return false;
    }

    if (isError) {
        return true;
    }

    if (typeof result !== 'object' || result === null) {
        return false;
    }

    const {error, opened} = result as {error?: unknown; opened?: unknown};

    return typeof error === 'string' || opened === false;
};

const isArtifactLink = (call: ArtifactOpenCallI): boolean =>
    ARTIFACT_OPEN_META[call.toolName] !== undefined && !isFailedArtifactOpen(call);

export const ARTIFACT_OPEN_TOOL_NAMES: ReadonlySet<string> = new Set(Object.keys(ARTIFACT_OPEN_META));

const openArtifactTab = (toolName: string, args: Record<string, unknown> | undefined) => {
    const name = typeof args?.name === 'string' && args.name ? args.name : 'Untitled';

    const resourceKind = findResourceKindByOpenToolName(toolName);

    if (resourceKind) {
        const resourceId = args?.[AI_HUB_RESOURCES[resourceKind].idArgument];

        if (resourceId != null && resourceId !== '') {
            aiHubTabsStore
                .getState()
                .openResourceTab({kind: resourceKind, name, resourceId: String(resourceId)}, {addToContext: false});
        }

        return;
    }

    if (toolName === 'openAiAgentTab' && typeof args?.aiAgentId === 'string' && args.aiAgentId) {
        aiHubTabsStore.getState().openAiAgentTab({aiAgentId: args.aiAgentId, name}, {addToContext: false});
    } else if (
        toolName === 'openCustomComponentTab' &&
        args?.customComponentId != null &&
        args.customComponentId !== ''
    ) {
        aiHubTabsStore
            .getState()
            .openCustomComponentTab({customComponentId: String(args.customComponentId), name}, {addToContext: false});
    } else if (toolName === 'openCodeWorkflowTab' && args?.projectId != null && args.projectId !== '') {
        void openCodeWorkflowArtifactTab(
            String(args.projectId),
            name,
            typeof args.language === 'string' ? args.language : undefined
        );
    } else if (
        toolName === 'openWorkflowTab' &&
        typeof args?.workflowId === 'string' &&
        args?.projectId != null &&
        args.projectId !== '' &&
        args?.projectWorkflowId != null
    ) {
        aiHubTabsStore.getState().openWorkflowTab(
            {
                name,
                projectId: String(args.projectId),
                projectWorkflowId: Number(args.projectWorkflowId),
                workflowId: args.workflowId,
            },
            {addToContext: false}
        );
    }
};

interface ArtifactLinkProps {
    args: Record<string, unknown> | undefined;
    toolName: string;
}

const ArtifactLink = ({args, toolName}: ArtifactLinkProps) => {
    const meta = ARTIFACT_OPEN_META[toolName];
    const Icon = meta.icon;
    const name = typeof args?.name === 'string' && args.name ? args.name : 'Untitled';

    return (
        <button
            className="mt-2 flex w-full items-center gap-2.5 rounded-lg border border-border bg-surface-neutral-secondary px-3 py-2 text-left hover:bg-accent/50"
            onClick={() => openArtifactTab(toolName, args)}
            type="button"
        >
            <Icon className="size-4 shrink-0 text-muted-foreground" />

            <span className="flex min-w-0 flex-col">
                <span className="truncate text-sm font-medium text-content-brand-primary group-hover:underline">
                    {name}
                </span>

                <span className="text-xs text-muted-foreground">{meta.kind}</span>
            </span>
        </button>
    );
};

const ToolCallProgress = ({toolCallId}: {toolCallId?: string}) => {
    const liveEntry = useAiChatToolCallStore((state) => (toolCallId ? state.toolCalls[toolCallId] : undefined));

    return liveEntry ? <AiHubSubagentProgress entry={liveEntry} /> : null;
};

interface AiHubToolCallRendererProps {
    args?: Record<string, unknown>;
    argsText?: string;
    isError?: boolean;
    result?: unknown;
    toolCallId?: string;
    toolName: string;
}

const AiHubToolCallRenderer = ({args, argsText, isError, result, toolCallId, toolName}: AiHubToolCallRendererProps) => {
    const liveEntry = useAiChatToolCallStore((state) => (toolCallId ? state.toolCalls[toolCallId] : undefined));

    const callStatus: ToolCallEntryI['status'] = liveEntry
        ? liveEntry.status
        : result !== undefined
          ? isError
              ? 'error'
              : 'success'
          : 'running';

    const mergedArgs = liveEntry?.args ?? args;
    const mergedResult = liveEntry?.result ?? result;

    const artifactOpenFailed = isFailedArtifactOpen({
        isError: callStatus === 'error',
        result: mergedResult,
        toolName,
    });

    const status = artifactOpenFailed ? 'error' : callStatus;

    if (ARTIFACT_OPEN_META[toolName] && !artifactOpenFailed) {
        return <ArtifactLink args={mergedArgs} toolName={toolName} />;
    }

    const argsSummary = mergedArgs ? summarizeArgs(mergedArgs) : argsText ? truncate(argsText, 80) : '';
    const hasArgs = mergedArgs != null && Object.keys(mergedArgs).length > 0;

    return (
        <Collapsible className="group flex w-full flex-col text-sm">
            <CollapsibleTrigger className="flex w-full min-w-0 items-center gap-2 px-3 py-2 text-left text-muted-foreground hover:bg-accent/50">
                <span className="shrink-0 text-foreground">{toolName}</span>

                {argsSummary && <span className="truncate text-xs">- {argsSummary}</span>}

                {status !== 'success' && <StatusIcon className="shrink-0" status={status} />}

                <ChevronRightIcon className="ml-auto size-3.5 shrink-0 group-data-[state=open]:hidden" />

                <ChevronDownIcon className="ml-auto hidden size-3.5 shrink-0 group-data-[state=open]:block" />
            </CollapsibleTrigger>

            <CollapsibleContent className="flex flex-col gap-2 border-t border-border px-3 py-2">
                {hasArgs && <ToolFallbackArgs argsText={JSON.stringify(mergedArgs, null, 2)} />}

                <ToolFallbackResult result={mergedResult ?? undefined} />

                {!hasArgs && mergedResult == null && (
                    <div className="text-xs text-muted-foreground italic">No input or result.</div>
                )}
            </CollapsibleContent>
        </Collapsible>
    );
};

const RUNNING_TOOL_CALL_LABELS: Record<string, string> = {
    buildWorkflow: 'Building workflow...',
    importWorkflow: 'Importing workflow...',
};

export interface AiHubToolGroupPartI {
    toolCallId?: string;
    toolName: string;
}

const ToolGroupExpandedContext = createContext(true);

interface AiHubToolGroupHeaderProps {
    expanded: boolean;
    onToggle: () => void;
    toolParts: AiHubToolGroupPartI[];
}

export const AiHubToolGroupHeader = ({expanded, onToggle, toolParts}: AiHubToolGroupHeaderProps) => {
    const runningToolName = useAiChatToolCallStore(
        (state) =>
            toolParts.find(
                (toolPart) => toolPart.toolCallId && state.toolCalls[toolPart.toolCallId]?.status === 'running'
            )?.toolName
    );

    const label = runningToolName
        ? (RUNNING_TOOL_CALL_LABELS[runningToolName] ?? `Running ${runningToolName}...`)
        : `Ran ${toolParts.length} ${toolParts.length === 1 ? 'tool' : 'tools'}`;

    return (
        <button
            aria-expanded={expanded}
            className="flex w-fit items-center gap-1.5 text-sm text-muted-foreground hover:text-foreground"
            onClick={onToggle}
            type="button"
        >
            {runningToolName && <Loader2Icon className="size-3.5 animate-spin" />}

            <span role={runningToolName ? 'status' : undefined}>{label}</span>

            {expanded ? <ChevronDownIcon className="size-3.5" /> : <ChevronRightIcon className="size-3.5" />}
        </button>
    );
};

interface AiHubToolGroupProps {
    endIndex: number;
    startIndex: number;
}

export const AiHubToolGroup = ({children, endIndex, startIndex}: PropsWithChildren<AiHubToolGroupProps>) => {
    const [expanded, setExpanded] = useState(false);

    const content = useAuiState((state) => state.message.content);

    const toolParts = useMemo(
        () =>
            content
                .slice(startIndex, endIndex + 1)
                .filter(
                    (part) =>
                        part.type === 'tool-call' && !isArtifactLink(part) && !isToolApprovalArtifact(part.artifact)
                )
                .map((part) => {
                    const toolCallPart = part as AiHubToolGroupPartI;

                    return {toolCallId: toolCallPart.toolCallId, toolName: toolCallPart.toolName};
                }),
        [content, endIndex, startIndex]
    );

    if (toolParts.length === 0) {
        return <>{children}</>;
    }

    return (
        <div className="mt-2 flex flex-col">
            <AiHubToolGroupHeader
                expanded={expanded}
                onToggle={() => setExpanded((previousExpanded) => !previousExpanded)}
                toolParts={toolParts}
            />

            <ToolGroupExpandedContext.Provider value={expanded}>
                <div
                    className={twMerge(
                        expanded &&
                            'mt-2 flex flex-col divide-y divide-border overflow-hidden rounded-lg border border-border'
                    )}
                >
                    {children}
                </div>
            </ToolGroupExpandedContext.Provider>
        </div>
    );
};

export const AiHubToolCallFallback = ({
    approval,
    args,
    argsText,
    artifact,
    isError,
    respondToApproval,
    result,
    toolCallId,
    toolName,
}: ToolCallMessagePartProps) => {
    const groupExpanded = useContext(ToolGroupExpandedContext);

    if (approval && isToolApprovalArtifact(artifact)) {
        return (
            <AiHubToolApprovalCard
                approval={approval}
                args={args}
                artifact={artifact}
                respondToApproval={respondToApproval}
                toolName={toolName}
            />
        );
    }

    if (!groupExpanded && !isArtifactLink({isError, result, toolName})) {
        return <ToolCallProgress toolCallId={toolCallId} />;
    }

    return (
        <>
            <AiHubToolCallRenderer
                args={args}
                argsText={argsText}
                isError={isError}
                result={result}
                toolCallId={toolCallId}
                toolName={toolName}
            />

            <div className="px-3 pb-2 empty:hidden">
                <ToolCallProgress toolCallId={toolCallId} />
            </div>
        </>
    );
};
