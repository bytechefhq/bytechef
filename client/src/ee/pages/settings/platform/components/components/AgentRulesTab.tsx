import ComponentRulesTab from '@/ee/pages/settings/automation/ai/rules/ComponentRulesTab';
import ComponentRules2 from '@/ee/pages/settings/automation/ai/rules2/ComponentRules2';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';

const AgentRulesTab = () => {
    const isFeatureFlagEnabled = useFeatureFlagsStore();

    if (isFeatureFlagEnabled('ff-7980')) {
        return <ComponentRules2 workspaceId={null} />;
    }

    return (
        <div className="flex w-full flex-1 flex-col px-6 pb-4 3xl:mx-auto 3xl:w-4/5">
            <ComponentRulesTab workspaceId={null} />
        </div>
    );
};

export default AgentRulesTab;
