import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import {Button} from '@/components/ui/button';
import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import ComponentRuleList, {
    type ComponentRuleItemType,
} from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleList';
import ComponentRuleSettingsForms from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleSettingsForms';
import ObserveModeNotice from '@/ee/pages/settings/automation/ai/rules/components/ObserveModeNotice';
import {useComponentRuleSettingsQuery, useComponentRulesQuery} from '@/shared/middleware/graphql';
import {ShieldCheckIcon} from 'lucide-react';
import {useState} from 'react';

interface ComponentRulesTabProps {
    workspaceId?: string;
}

const ComponentRulesTab = ({workspaceId}: ComponentRulesTabProps) => {
    const [dialogOpen, setDialogOpen] = useState(false);
    const [editedComponentRule, setEditedComponentRule] = useState<ComponentRuleItemType | undefined>(undefined);

    const {data, error, isLoading} = useComponentRulesQuery(
        {componentName: undefined, workspaceId},
        {enabled: workspaceId !== undefined}
    );
    const {data: componentRuleSettingsData} = useComponentRuleSettingsQuery(
        {workspaceId},
        {enabled: workspaceId !== undefined}
    );

    const componentRules = data?.componentRules ?? [];
    const componentRuleSettings = componentRuleSettingsData?.componentRuleSettings;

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
                            <Button onClick={handleAdd}>Add Rule</Button>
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
                            button={<Button onClick={handleAdd}>Add Rule</Button>}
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
