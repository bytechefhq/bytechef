import McpIntegrationInstanceConfigurationWorkflowDialog from '@/ee/pages/embedded/mcp-servers/components/McpIntegrationInstanceConfigurationWorkflowDialog';
import McpComponentDialog from '@/ee/pages/embedded/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';
import McpServerSheet from '@/shared/components/mcp-server/McpServerSheet';
import {McpServerTabsProps} from '@/shared/components/mcp-server/McpServerTabs';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {
    McpServer,
    Tag,
    useMcpAutomationProjectConfigurationsByServerIdQuery,
    useMcpIntegrationInstanceConfigurationsByServerIdQuery,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useState} from 'react';

import {McpIntegrationInstanceConfigurationWorkflowItemType} from '../mcp-integration-instance-configuration-list/hooks/useMcpIntegrationInstanceConfigurationList';
import McpServerListItem from './McpServerListItem';
import McpServerToolsContent from './McpServerToolsContent';
import useMcpServerList from './hooks/useMcpServerList';

interface McpServerListProps {
    mcpServers: McpServer[];
    tags?: Tag[];
}

interface McpServerListEntryProps extends Omit<McpServerTabsProps, 'workflowToolCount'> {
    tags?: Tag[];
}

const McpServerListEntry = ({tags, ...mcpServerTabsProps}: McpServerListEntryProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {mcpServer} = mcpServerTabsProps;

    const {data: mcpIntegrationInstanceConfigurationsData} = useMcpIntegrationInstanceConfigurationsByServerIdQuery({
        mcpServerId: mcpServer.id!,
    });

    const {data: mcpAutomationProjectConfigurationsData} = useMcpAutomationProjectConfigurationsByServerIdQuery({
        mcpServerId: mcpServer.id!,
    });

    const mcpIntegrationInstanceConfigurations =
        mcpIntegrationInstanceConfigurationsData?.mcpIntegrationInstanceConfigurationsByServerId?.filter(
            (integration) => integration !== null
        ) || [];

    const mcpIntegrationInstanceConfigurationWorkflows: McpIntegrationInstanceConfigurationWorkflowItemType[] =
        mcpIntegrationInstanceConfigurations
            .flatMap((integration) => integration?.mcpIntegrationInstanceConfigurationWorkflows || [])
            .filter((workflow): workflow is NonNullable<typeof workflow> => workflow !== null);

    const mcpAutomationWorkflowCount = (
        mcpAutomationProjectConfigurationsData?.mcpAutomationProjectConfigurationsByServerId ?? []
    ).reduce(
        (workflowCount, mcpAutomationProjectConfiguration) =>
            workflowCount + mcpAutomationProjectConfiguration.workflows.length,
        0
    );

    const workflowToolCount = mcpIntegrationInstanceConfigurationWorkflows.length + mcpAutomationWorkflowCount;

    return (
        <>
            <McpServerListItem
                mcpServer={mcpServer}
                onSelect={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={tags}
                workflowToolCount={workflowToolCount}
            />

            {sheetOpen && (
                <McpServerSheet
                    {...mcpServerTabsProps}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    workflowToolCount={workflowToolCount}
                />
            )}
        </>
    );
};

const HIDDEN_MCP_SERVER_URL_HINT = 'Only members who can edit this server can see its URL.';

const McpServerList = ({mcpServers, tags}: McpServerListProps) => {
    const canCreateConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');
    const canEditMcpServer = useHasEmbeddedScope('MCP_EDIT');
    const isTenantAdmin = useIsTenantAdmin();

    const {createHandleRefresh, sortedMcpServers} = useMcpServerList(mcpServers);

    return (
        <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            <WorkflowReadOnlyProvider
                value={{
                    useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                }}
            >
                {sortedMcpServers.map((mcpServer) => {
                    return (
                        <McpServerListEntry
                            canAddWorkflows={canEditMcpServer && canCreateConfiguration}
                            canEdit={canEditMcpServer}
                            connectContent={
                                <div className="flex-1 space-y-4">
                                    <h2 className="font-semibold text-foreground">Server URL</h2>

                                    {canEditMcpServer && mcpServer.url ? (
                                        <McpServerConfigurationCode
                                            codeSnippet={mcpServer.url}
                                            onRefresh={isTenantAdmin ? createHandleRefresh(mcpServer.id!) : undefined}
                                        />
                                    ) : (
                                        <div className="space-y-1">
                                            <span className="text-sm text-muted-foreground italic">Hidden</span>

                                            <p className="text-xs text-muted-foreground">
                                                {HIDDEN_MCP_SERVER_URL_HINT}
                                            </p>
                                        </div>
                                    )}
                                </div>
                            }
                            key={mcpServer.id}
                            mcpComponentDialog={McpComponentDialog}
                            mcpServer={mcpServer}
                            tags={tags}
                            toolsContent={McpServerToolsContent}
                            workflowDialog={McpIntegrationInstanceConfigurationWorkflowDialog}
                            workflowsAddButtonHidden
                        />
                    );
                })}
            </WorkflowReadOnlyProvider>
        </div>
    );
};

export default McpServerList;
