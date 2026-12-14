import {type ComponentRuleLevelType} from '@/shared/components/copilot/stores/useCopilotStore';
import {AGENT_RULES_SETTINGS_PATH, WORKSPACE_AGENT_RULES_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';

export type AgentRulesLevelType = 'organization' | 'workspace';

export const AGENT_RULES_PATHS: Record<AgentRulesLevelType, string> = {
    organization: AGENT_RULES_SETTINGS_PATH,
    workspace: WORKSPACE_AGENT_RULES_SETTINGS_PATH,
};

export const AGENT_RULES_COPILOT_LEVELS: Record<AgentRulesLevelType, ComponentRuleLevelType> = {
    organization: 'ORGANIZATION',
    workspace: 'WORKSPACE',
};

export const getAgentRulesLevel = (workspaceId: string | null): AgentRulesLevelType =>
    workspaceId === null ? 'organization' : 'workspace';
