import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {
    AppAgentApproval,
    AppAgentBlock,
    AppAgentSource,
    AppAgentState,
    AppAgentToolKind,
} from '@/shared/middleware/graphql';

export const EVERYONE_TEXT = 'Everyone who can open this app can use it through the agent.';

export const toAgentTool = (
    tool: Partial<AppAgentType['abilities']['tools'][number]> = {}
): AppAgentType['abilities']['tools'][number] => ({
    approval: AppAgentApproval.None,
    block: AppAgentBlock.Never,
    componentName: 'slack',
    depth: 0,
    kind: AppAgentToolKind.Tool,
    label: 'Slack: Send message',
    name: 'sendMessage',
    state: AppAgentState.Available,
    viaAgent: null,
    ...tool,
});

export const toAgentAbilities = (abilities: Partial<AppAgentType['abilities']> = {}): AppAgentType['abilities'] => ({
    chatMemory: true,
    label: 'Support agent',
    mayAskByItself: false,
    notesAndSkillChangesOff: false,
    rulesRead: true,
    source: AppAgentSource.Deployed,
    state: AppAgentState.Available,
    tools: [toAgentTool()],
    ...abilities,
});

export const toAppAgent = (appAgent: Partial<AppAgentType> = {}): AppAgentType => ({
    abilities: toAgentAbilities(),
    key: 'support',
    projectDeploymentId: null,
    projectName: 'Shared',
    projectUuid: 'project-4',
    usedAsWorkflow: false,
    workflowUuid: 'agent-41',
    ...appAgent,
});
