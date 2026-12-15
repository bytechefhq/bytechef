import PageLoader from '@/components/PageLoader';
import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import {type AgentRulesLevelType} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import ComponentRules2 from '@/ee/pages/settings/automation/ai/rules2/ComponentRules2';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

interface AgentRulesPanelProps {
    level: AgentRulesLevelType;
}

const AgentRulesPanel = ({level}: AgentRulesPanelProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    const workspaceId = level === 'organization' ? null : currentWorkspaceId?.toString();

    return (
        <PageLoader loading={workspaceId === undefined}>
            {workspaceId !== undefined &&
                (isFeatureFlagEnabled('ff-7980') ? (
                    <ComponentRules2 key={workspaceId} workspaceId={workspaceId} />
                ) : (
                    <div className="flex w-full flex-1 flex-col px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                        <ComponentRulesTab key={workspaceId} workspaceId={workspaceId} />
                    </div>
                ))}
        </PageLoader>
    );
};

export default AgentRulesPanel;
