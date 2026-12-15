import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AiHubResourceRowList from '@/ee/pages/automation/ai-hub/resources/AiHubResourceRowList';
import {AiHubResourceViewerProps} from '@/ee/pages/automation/ai-hub/resources/AiHubResourceViewerProps';
import ComponentRuleDialog from '@/ee/pages/settings/automation/ai/rules/components/ComponentRuleDialog';
import ComponentRuleRow2 from '@/ee/pages/settings/automation/ai/rules2/components/ComponentRuleRow2';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useComponentRulesQuery} from '@/shared/middleware/graphql';
import {useState} from 'react';

const AiHubComponentRuleViewer = ({resourceId}: AiHubResourceViewerProps) => {
    const [dialogOpen, setDialogOpen] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const workspaceId = currentWorkspaceId == null ? null : String(currentWorkspaceId);

    const {data, error, isLoading} = useComponentRulesQuery(
        {componentName: undefined, workspaceId},
        {enabled: workspaceId !== null}
    );

    const componentRule = data?.componentRules.find(({id}) => id === resourceId);

    if (error && !data) {
        return <AiHubViewerMessage message="Failed to load the agent rule." />;
    }

    if (isLoading || workspaceId === null) {
        return <AiHubViewerLoading label="Loading agent rule..." />;
    }

    if (!componentRule) {
        return <AiHubViewerMessage message="This agent rule no longer exists. It may have been deleted." />;
    }

    return (
        <div className="flex size-full flex-col overflow-y-auto p-3">
            <AiHubResourceRowList label="Agent Rule">
                <ComponentRuleRow2
                    componentRule={componentRule}
                    onEdit={() => setDialogOpen(true)}
                    workspaceId={workspaceId}
                />
            </AiHubResourceRowList>

            <ComponentRuleDialog
                componentRule={componentRule}
                onOpenChange={setDialogOpen}
                open={dialogOpen}
                workspaceId={workspaceId}
            />
        </div>
    );
};

export default AiHubComponentRuleViewer;
