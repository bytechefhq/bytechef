import Button from '@/components/Button/Button';
import {McpServer} from '@/shared/middleware/graphql';
import {PlusIcon} from 'lucide-react';

import McpWorkflowToolsSection from '../McpWorkflowToolsSection';
import McpAutomationProjectConfigurationDialog from './McpAutomationProjectConfigurationDialog';
import McpAutomationProjectConfigurationListItem from './McpAutomationProjectConfigurationListItem';
import useMcpAutomationProjectConfigurationList from './hooks/useMcpAutomationProjectConfigurationList';

interface McpAutomationProjectConfigurationListProps {
    canAddAutomations?: boolean;
    mcpServer: McpServer;
}

const McpAutomationProjectConfigurationList = ({
    canAddAutomations = true,
    mcpServer,
}: McpAutomationProjectConfigurationListProps) => {
    const {isLoading, mcpAutomationProjectConfigurations} = useMcpAutomationProjectConfigurationList(mcpServer.id);

    return (
        <McpWorkflowToolsSection
            action={
                canAddAutomations && (
                    <McpAutomationProjectConfigurationDialog
                        mcpServer={mcpServer}
                        triggerNode={
                            <Button icon={<PlusIcon />} label="Add Automations" size="sm" variant="secondary" />
                        }
                    />
                )
            }
            className="mt-6"
            emptyMessage="No automations added to this server."
            isEmpty={mcpAutomationProjectConfigurations.length === 0}
            isLoading={isLoading}
            title="Automations"
        >
            {mcpAutomationProjectConfigurations.map((mcpAutomationProjectConfiguration) => (
                <McpAutomationProjectConfigurationListItem
                    key={mcpAutomationProjectConfiguration.id}
                    mcpAutomationProjectConfiguration={mcpAutomationProjectConfiguration}
                    mcpServer={mcpServer}
                />
            ))}
        </McpWorkflowToolsSection>
    );
};

export default McpAutomationProjectConfigurationList;
