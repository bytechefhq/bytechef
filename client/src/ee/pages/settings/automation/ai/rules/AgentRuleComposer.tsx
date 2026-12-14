import PageLoader from '@/components/PageLoader';
import useAgentRuleComposer from '@/ee/pages/settings/automation/ai/rules/hooks/useAgentRuleComposer';
import {
    AGENT_RULES_PATHS,
    type AgentRulesLevelType,
} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import CopilotComposer from '@/shared/components/copilot/CopilotComposer';
import CopilotComposerLayout from '@/shared/components/copilot/CopilotComposerLayout';
import {type CopilotSuggestionType} from '@/shared/components/copilot/copilotSuggestions';
import {type ContextType, MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {Navigate} from 'react-router-dom';

const COMPOSER_PLACEHOLDER = 'Describe the rule you want to create...';

const COPILOT_CONTEXTS: Record<AgentRulesLevelType, ContextType> = {
    organization: {
        mode: MODE.BUILD,
        parameters: {ruleLevel: 'ORGANIZATION'},
        source: Source.COMPONENT_RULE,
    },
    workspace: {
        mode: MODE.BUILD,
        parameters: {ruleLevel: 'WORKSPACE'},
        source: Source.COMPONENT_RULE,
    },
};

const DESCRIPTIONS: Record<AgentRulesLevelType, string> = {
    organization: 'Describe a rule for AI agents in every workspace. Copilot asks you to confirm it before saving.',
    workspace: 'Describe a rule for AI agents in this workspace. Copilot asks you to confirm it before saving.',
};

const SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'to addresses outside our domain',
        prompt: 'Create a rule that blocks Gmail sends to external domains.',
        title: 'Block Gmail sends',
    },
    {
        label: 'before a Slack message is sent',
        prompt: 'Create a rule that requires approval before a Slack message is sent.',
        title: 'Require approval',
    },
    {
        label: 'an agent makes for later review',
        prompt: 'Create a rule that tags every HTTP request an agent makes.',
        title: 'Tag HTTP requests',
    },
];

interface AgentRuleComposerProps {
    level: AgentRulesLevelType;
}

const AgentRuleComposer = ({level}: AgentRuleComposerProps) => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {handleClose} = useAgentRuleComposer(level);

    if (!copilotEnabled) {
        return <Navigate replace to={AGENT_RULES_PATHS[level]} />;
    }

    const workspaceLoading = level === 'workspace' && currentWorkspaceId === undefined;

    return (
        <CopilotComposerLayout
            backLabel="Back to agent rules"
            description={DESCRIPTIONS[level]}
            onBack={handleClose}
            title="Create Agent Rule With AI"
        >
            <PageLoader loading={workspaceLoading}>
                <div className="flex min-h-0 flex-1 justify-center">
                    <CopilotComposer
                        composerPlaceholder={COMPOSER_PLACEHOLDER}
                        context={COPILOT_CONTEXTS[level]}
                        hidePanelHeader
                        onClose={handleClose}
                        panelClassName="max-w-none"
                        suggestions={SUGGESTIONS}
                    />
                </div>
            </PageLoader>
        </CopilotComposerLayout>
    );
};

export default AgentRuleComposer;
