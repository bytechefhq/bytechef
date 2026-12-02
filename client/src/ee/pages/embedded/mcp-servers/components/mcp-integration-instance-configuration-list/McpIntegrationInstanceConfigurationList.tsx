import Button from '@/components/Button/Button';
import {McpServer} from '@/shared/middleware/graphql';
import {PlusIcon} from 'lucide-react';

import McpWorkflowToolsSection from '../McpWorkflowToolsSection';
import McpIntegrationInstanceConfigurationListItem from './McpIntegrationInstanceConfigurationListItem';
import useMcpIntegrationInstanceConfigurationList from './hooks/useMcpIntegrationInstanceConfigurationList';

interface McpIntegrationInstanceConfigurationListProps {
    canAddIntegrations?: boolean;
    mcpServer: McpServer;
    onAddIntegrationsClick: () => void;
}

const McpIntegrationInstanceConfigurationList = ({
    canAddIntegrations = true,
    mcpServer,
    onAddIntegrationsClick,
}: McpIntegrationInstanceConfigurationListProps) => {
    const {isLoading, mcpIntegrationInstanceConfigurations} = useMcpIntegrationInstanceConfigurationList(mcpServer.id!);

    return (
        <McpWorkflowToolsSection
            action={
                canAddIntegrations && (
                    <Button
                        icon={<PlusIcon />}
                        label="Add Integrations"
                        onClick={onAddIntegrationsClick}
                        size="sm"
                        variant="secondary"
                    />
                )
            }
            emptyMessage="No integrations added to this server."
            isEmpty={!mcpIntegrationInstanceConfigurations?.length}
            isLoading={isLoading}
            title="Integrations"
        >
            {mcpIntegrationInstanceConfigurations?.map((mcpIntegrationInstanceConfiguration) => (
                <McpIntegrationInstanceConfigurationListItem
                    key={mcpIntegrationInstanceConfiguration.id}
                    mcpIntegrationInstanceConfiguration={mcpIntegrationInstanceConfiguration}
                />
            ))}
        </McpWorkflowToolsSection>
    );
};

export default McpIntegrationInstanceConfigurationList;
