import {Input} from '@/components/Input/Input';
import Switch from '@/components/Switch/Switch';
import AgentRespondentsField from '@/pages/automation/agents/components/detail/AgentRespondentsField';
import AgentSettingRow from '@/pages/automation/agents/components/detail/AgentSettingRow';
import {useAiAgentChannelDefinitions} from '@/pages/automation/agents/hooks/useAiAgentChannelDefinitions';
import getAgentMutationScope from '@/pages/automation/agents/utils/getAgentMutationScope';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {canAskForApproval} from '@/shared/components/mcp-server/utils/mcpToolPermissions';
import {
    AiAgentChannel,
    AiAgentElement,
    AiAgentRespondent,
    AiAgentRespondentsProblem,
    useAddAiAgentElementMutation,
    useDeleteAiAgentElementMutation,
    useUpdateAiAgentElementMutation,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {toast} from 'sonner';

const APPROVAL_TASK_COMPONENT_NAME = 'approvalTask';

interface AgentApprovalSettingsProps {
    agentId: string;
    channels: AiAgentChannel[];
    elements: AiAgentElement[];
    externalChangeRevision?: number;
    respondents: AiAgentRespondent[];
    respondentsProblem?: AiAgentRespondentsProblem | null;
}

const AgentApprovalSettings = ({
    agentId,
    channels,
    elements,
    externalChangeRevision = 0,
    respondents,
    respondentsProblem,
}: AgentApprovalSettingsProps) => {
    const {definitionsByType} = useAiAgentChannelDefinitions();

    const {data: approvalTaskComponents} = useGetComponentDefinitionsQuery({
        clusterElementDefinitions: true,
        include: [APPROVAL_TASK_COMPONENT_NAME],
    });

    const deliveryChannelLabels = channels
        .map((channel) => definitionsByType[channel.channelType])
        .filter((definition) => definition?.approvalCapable)
        .map((definition) => definition.title);

    const hasScheduleChannel = channels.some((channel) => channel.channelType === 'schedule');

    const gateElement = elements.find((element) => element.kind === 'APPROVAL_GATE');
    const approvalToolElement = elements.find((element) => element.kind === 'APPROVAL_TOOL');

    const hasRespondents = respondents.length > 0 || !!respondentsProblem;

    const canAsk =
        !!gateElement ||
        !!approvalToolElement ||
        elements.some(
            (element) =>
                element.kind === 'TOOL' &&
                element.parameters?.componentName === MCP_CLIENT_COMPONENT_NAME &&
                canAskForApproval(element.parameters.parameters)
        );

    const isApprovalTaskDisabled =
        !!approvalTaskComponents &&
        !approvalTaskComponents.some((component) => component.name === APPROVAL_TASK_COMPONENT_NAME);

    const getApprovalTasksText = () => {
        if (isApprovalTaskDisabled) {
            if (deliveryChannelLabels.length === 0) {
                return 'An administrator disabled the Approval Task component, so a run fails when it needs an approval.';
            }

            return hasRespondents
                ? 'An administrator disabled the Approval Task component, so listed people are asked only over these channels. A run fails when none of them can deliver an approval.'
                : 'An administrator disabled the Approval Task component, so a run fails when none of these channels can deliver an approval.';
        }

        if (hasRespondents) {
            return 'Each listed person also gets every approval under Approval Tasks.';
        }

        return hasScheduleChannel
            ? 'A run started by the schedule has no conversation to ask in, so each approval is also listed under Approval Tasks, where an administrator decides it.'
            : 'If no channel can ask, for example because a workflow without a chat calls the agent, the approval is listed under Approval Tasks, where an administrator decides it.';
    };

    const queryClient = useQueryClient();

    const onError = (error: unknown) => toast.error(error instanceof Error ? error.message : 'Failed to save.');

    const addAiAgentElementMutation = useAddAiAgentElementMutation({
        onError,
        onSuccess: () => invalidateAgentQueries(queryClient),
        scope: getAgentMutationScope(agentId),
    });

    const updateAiAgentElementMutation = useUpdateAiAgentElementMutation({
        onError,
        onSuccess: () => invalidateAgentQueries(queryClient),
        scope: getAgentMutationScope(agentId),
    });

    const deleteAiAgentElementMutation = useDeleteAiAgentElementMutation({
        onError,
        onSuccess: () => invalidateAgentQueries(queryClient),
        scope: getAgentMutationScope(agentId),
    });

    const isBusy =
        addAiAgentElementMutation.isPending ||
        updateAiAgentElementMutation.isPending ||
        deleteAiAgentElementMutation.isPending;

    const handleGateExpiryBlur = (value: string) => {
        if (!gateElement) {
            return;
        }

        const trimmed = value.trim();

        if (!trimmed) {
            return;
        }

        const days = Number(trimmed);

        if (!Number.isFinite(days) || days <= 0) {
            return;
        }

        updateAiAgentElementMutation.mutate({
            input: {
                id: gateElement.id,
                parameters: {approvalExpiresIn: Math.trunc(days), approvalExpiresInUnit: 'DAYS'},
            },
        });
    };

    const handleToolApprovalToggle = (checked: boolean) => {
        if (checked && !gateElement) {
            addAiAgentElementMutation.mutate({input: {agentId, kind: 'APPROVAL_GATE'}});

            return;
        }

        if (!checked && gateElement) {
            deleteAiAgentElementMutation.mutate({id: gateElement.id});
        }
    };

    const handleRequestApprovalToggle = (checked: boolean) => {
        if (checked && !approvalToolElement) {
            addAiAgentElementMutation.mutate({input: {agentId, kind: 'APPROVAL_TOOL'}});

            return;
        }

        if (!checked && approvalToolElement) {
            deleteAiAgentElementMutation.mutate({id: approvalToolElement.id});
        }
    };

    return (
        <>
            <AgentSettingRow
                control={
                    <Switch
                        aria-label="Agent may request approval"
                        checked={!!approvalToolElement}
                        disabled={isBusy}
                        id="agent-approval-request"
                        onCheckedChange={handleRequestApprovalToggle}
                    />
                }
                controlId="agent-approval-request"
                description="Adds a tool the agent's LLM can call mid-turn to ask a human a question."
                label="Agent may request approval"
            />

            <AgentSettingRow
                control={
                    <Switch
                        aria-label="Tool approval"
                        checked={!!gateElement}
                        disabled={isBusy}
                        id="agent-approval-gate"
                        onCheckedChange={handleToolApprovalToggle}
                    />
                }
                controlId="agent-approval-gate"
                description="Pauses tools marked “Requires approval” until a human approves them."
                label="Tool approval"
            />

            {gateElement && (
                <div className="ml-1 space-y-4 border-l border-stroke-neutral-secondary pl-4">
                    <AgentSettingRow
                        control={
                            <Input
                                className="w-56"
                                defaultValue={
                                    gateElement.parameters?.approvalExpiresIn != null
                                        ? String(gateElement.parameters.approvalExpiresIn)
                                        : ''
                                }
                                disabled={isBusy}
                                id="agent-approval-gate-expiry"
                                key={externalChangeRevision}
                                min={1}
                                onBlur={(event) => handleGateExpiryBlur(event.target.value)}
                                placeholder="60"
                                type="number"
                            />
                        }
                        controlId="agent-approval-gate-expiry"
                        label="Approval expires after (days)"
                    />
                </div>
            )}

            {(approvalToolElement || gateElement) && (
                <p className="text-sm text-muted-foreground">
                    {deliveryChannelLabels.length > 0
                        ? `Approvals are delivered to the agent's channels: ${deliveryChannelLabels.join(', ')}.`
                        : 'This agent has no channel that can carry an approval.'}

                    {` ${getApprovalTasksText()}`}
                </p>
            )}

            {(canAsk || hasRespondents) && (
                <AgentRespondentsField
                    agentId={agentId}
                    respondents={respondents}
                    respondentsProblem={respondentsProblem}
                />
            )}
        </>
    );
};

export default AgentApprovalSettings;
