import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import ComponentRuleList, {
    type ComponentRuleItemType,
} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import ComponentRuleSettingsForms from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsForms';
import NewRuleMenu from '@/ee/pages/settings/automation/ai/rules/components/NewRuleMenu';
import ObserveModeNotice from '@/ee/pages/settings/automation/ai/rules/components/ObserveModeNotice';
import useScopedComponentRules from '@/ee/pages/settings/automation/ai/rules/hooks/useScopedComponentRules';
import {getAgentRulesLevel} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import {useComponentRuleSettingsQuery} from '@/shared/middleware/graphql';
import {ShieldCheckIcon} from 'lucide-react';
import {useState} from 'react';

interface ComponentRulesTabProps {
    workspaceId: string | null;
}

const ComponentRulesTab = ({workspaceId}: ComponentRulesTabProps) => {
    const [dialogOpen, setDialogOpen] = useState(false);
    const [editedComponentRule, setEditedComponentRule] = useState<ComponentRuleItemType | undefined>(undefined);

    const {componentRules, error, isLoading} = useScopedComponentRules(workspaceId);
    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery({workspaceId});

    const componentRuleSettings = componentRuleSettingsData?.componentRuleSettings;

    const level = getAgentRulesLevel(workspaceId);

    const handleEdit = (componentRule: ComponentRuleItemType) => {
        setEditedComponentRule(componentRule);
        setDialogOpen(true);
    };

    const handleAdd = () => {
        setEditedComponentRule(undefined);
        setDialogOpen(true);
    };

    return (
        <PageLoader errors={[error]} loading={isLoading}>
            <div className="mt-4 flex flex-col gap-4">
                <ComponentRuleSettingsForms workspaceId={workspaceId} />

                {componentRuleSettings?.observeMode && <ObserveModeNotice />}

                {componentRules.length > 0 ? (
                    <>
                        <div className="flex justify-end">
                            <NewRuleMenu level={level} onWriteRuleClick={handleAdd} />
                        </div>

                        <ComponentRuleList
                            componentRules={componentRules}
                            onEdit={handleEdit}
                            workspaceId={workspaceId}
                        />
                    </>
                ) : (
                    <div className="flex flex-1 items-center justify-center py-12">
                        <EmptyList
                            button={<NewRuleMenu level={level} onWriteRuleClick={handleAdd} />}
                            icon={<ShieldCheckIcon className="size-12 text-content-neutral-tertiary" />}
                            message="Rules conditionally block or tag individual tool calls based on their input."
                            title="No Component Rules"
                        />
                    </div>
                )}
            </div>

            <ComponentRuleDialog
                componentRule={editedComponentRule}
                onOpenChange={setDialogOpen}
                open={dialogOpen}
                workspaceId={workspaceId}
            />
        </PageLoader>
    );
};

export default ComponentRulesTab;
