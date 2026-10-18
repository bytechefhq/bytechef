import {ToolFallbackArgs, ToolFallbackResult} from '@/components/assistant-ui/tool-fallback';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {ToolCallEntryI, useAiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {
    AlertCircleIcon,
    CheckCircle2Icon,
    ChevronDownIcon,
    ChevronRightIcon,
    Loader2Icon,
    WorkflowIcon,
    WrenchIcon,
} from 'lucide-react';
import {ComponentType} from 'react';
import {twMerge} from 'tailwind-merge';

import type {ToolCallMessagePartProps} from '@assistant-ui/react';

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
    openWorkflowTab: {icon: WorkflowIcon, kind: 'Workflow'},
};

export const ARTIFACT_OPEN_TOOL_NAMES: ReadonlySet<string> = new Set(Object.keys(ARTIFACT_OPEN_META));

const openArtifactTab = (toolName: string, args: Record<string, unknown> | undefined) => {
    const name = typeof args?.name === 'string' && args.name ? args.name : 'Untitled';

    if (
        toolName === 'openWorkflowTab' &&
        typeof args?.workflowId === 'string' &&
        args?.projectId != null &&
        args.projectId !== '' &&
        args?.projectWorkflowId != null
    ) {
        aiHubTabsStore.getState().openWorkflowTab({
            name,
            projectId: String(args.projectId),
            projectWorkflowId: Number(args.projectWorkflowId),
            workflowId: args.workflowId,
        });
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

    const status: ToolCallEntryI['status'] = liveEntry
        ? liveEntry.status
        : result !== undefined
          ? isError
              ? 'error'
              : 'success'
          : 'running';

    const mergedArgs = liveEntry?.args ?? args;
    const mergedResult = liveEntry?.result ?? result;

    if (ARTIFACT_OPEN_META[toolName]) {
        return <ArtifactLink args={mergedArgs} toolName={toolName} />;
    }

    const argsSummary = mergedArgs ? summarizeArgs(mergedArgs) : argsText ? truncate(argsText, 80) : '';
    const hasArgs = mergedArgs != null && Object.keys(mergedArgs).length > 0;

    return (
        <Collapsible className="group mt-2 flex w-full flex-col rounded-lg border border-border bg-surface-neutral-secondary text-sm">
            <CollapsibleTrigger className="flex w-full items-center gap-2 px-3 py-2 text-left hover:bg-accent/50">
                <ChevronRightIcon className="size-3.5 shrink-0 text-muted-foreground group-data-[state=open]:hidden" />

                <ChevronDownIcon className="hidden size-3.5 shrink-0 text-muted-foreground group-data-[state=open]:block" />

                <WrenchIcon className="size-4 text-muted-foreground" />

                <span className="truncate font-medium text-foreground">{toolName}</span>

                {argsSummary && <span className="truncate text-xs text-muted-foreground">- {argsSummary}</span>}

                <span className="ml-auto flex items-center gap-1">
                    <StatusIcon status={status} />
                </span>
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

interface RunningToolCallRowProps {
    toolCallId?: string;
    toolName: string;
}

const RunningToolCallRow = ({toolCallId, toolName}: RunningToolCallRowProps) => {
    const isRunning = useAiChatToolCallStore((state) =>
        toolCallId ? state.toolCalls[toolCallId]?.status === 'running' : false
    );

    if (!isRunning) {
        return null;
    }

    return (
        <div className="mt-2 flex items-center gap-2 text-sm text-muted-foreground" role="status">
            <Loader2Icon className="size-4 animate-spin" />

            <span>{RUNNING_TOOL_CALL_LABELS[toolName] ?? `Running ${toolName}...`}</span>
        </div>
    );
};

export const AiHubToolCallFallback = ({
    args,
    argsText,
    isError,
    result,
    toolCallId,
    toolName,
}: ToolCallMessagePartProps) => {
    const showToolCalls = useAiHubSettingsStore((state) => state.showToolCalls);

    if (!showToolCalls && !ARTIFACT_OPEN_META[toolName]) {
        return <RunningToolCallRow toolCallId={toolCallId} toolName={toolName} />;
    }

    return (
        <AiHubToolCallRenderer
            args={args}
            argsText={argsText}
            isError={isError}
            result={result}
            toolCallId={toolCallId}
            toolName={toolName}
        />
    );
};
