import Badge from '@/components/Badge/Badge';
import {McpServer, useAutomationProjectVersionsQuery} from '@/shared/middleware/graphql';
import hasNewerPublishedVersion from '@/shared/util/hasNewerPublishedVersion';
import {WorkflowIcon} from 'lucide-react';
import {useState} from 'react';

import McpAutomationProjectConfigurationDialog from './McpAutomationProjectConfigurationDialog';
import McpAutomationProjectConfigurationListItemDropdownMenu from './McpAutomationProjectConfigurationListItemDropdownMenu';
import McpAutomationProjectConfigurationWorkflowListItem from './McpAutomationProjectConfigurationWorkflowListItem';
import {McpAutomationProjectConfigurationItemType} from './hooks/useMcpAutomationProjectConfigurationList';

interface McpAutomationProjectConfigurationListItemProps {
    mcpAutomationProjectConfiguration: McpAutomationProjectConfigurationItemType;
    mcpServer?: McpServer;
}

const McpAutomationProjectConfigurationListItem = ({
    mcpAutomationProjectConfiguration,
    mcpServer,
}: McpAutomationProjectConfigurationListItemProps) => {
    const [showEditWorkflowsDialog, setShowEditWorkflowsDialog] = useState(false);

    const {data: projectVersionsData} = useAutomationProjectVersionsQuery({
        id: mcpAutomationProjectConfiguration.projectId,
    });

    const newerVersionAvailable = hasNewerPublishedVersion(
        projectVersionsData?.automationProjectVersions,
        mcpAutomationProjectConfiguration.projectVersion
    );

    return (
        <>
            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                <div className="flex items-center gap-2.5 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary px-3 py-1">
                    <WorkflowIcon className="size-6 shrink-0 text-content-neutral-secondary" />

                    <span className="min-w-0 flex-1 truncate text-sm">
                        <span className="font-medium">{mcpAutomationProjectConfiguration.projectName}</span>

                        <span className="ml-2 text-xs text-content-neutral-secondary">
                            {mcpAutomationProjectConfiguration.automationProjectConfigurationName}
                        </span>
                    </span>

                    <div className="mr-4 flex shrink-0 items-center gap-8">
                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        {!mcpAutomationProjectConfiguration.automationProjectConfigurationEnabled && (
                            <Badge label="Turned off" styleType="secondary-filled" weight="semibold" />
                        )}

                        <Badge
                            label={`V${mcpAutomationProjectConfiguration.projectVersion}`}
                            styleType="secondary-filled"
                            weight="semibold"
                        />
                    </div>

                    <McpAutomationProjectConfigurationListItemDropdownMenu
                        mcpAutomationProjectConfiguration={mcpAutomationProjectConfiguration}
                        onEditWorkflowsClick={() => setShowEditWorkflowsDialog(true)}
                    />
                </div>

                <div className="divide-y divide-stroke-neutral-primary px-3">
                    {mcpAutomationProjectConfiguration.workflows.map((workflow) => (
                        <McpAutomationProjectConfigurationWorkflowListItem
                            environmentId={mcpServer?.environmentId}
                            key={workflow.id}
                            projectName={mcpAutomationProjectConfiguration.projectName}
                            workflow={workflow}
                        />
                    ))}
                </div>
            </div>

            {showEditWorkflowsDialog && mcpServer && (
                <McpAutomationProjectConfigurationDialog
                    mcpAutomationProjectConfiguration={mcpAutomationProjectConfiguration}
                    mcpServer={mcpServer}
                    onClose={() => setShowEditWorkflowsDialog(false)}
                />
            )}
        </>
    );
};

export default McpAutomationProjectConfigurationListItem;
