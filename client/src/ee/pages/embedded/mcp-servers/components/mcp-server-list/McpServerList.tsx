import EmbeddedMcpServerSheet from '@/ee/pages/embedded/mcp-servers/components/EmbeddedMcpServerSheet';
import McpIntegrationInstanceConfigurationWorkflowDialog from '@/ee/pages/embedded/mcp-servers/components/McpIntegrationInstanceConfigurationWorkflowDialog';
import McpComponentDialog from '@/ee/pages/embedded/mcp-servers/components/mcp-component-dialog/McpComponentDialog';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';
import {McpServerTabsProps} from '@/shared/components/mcp-server/McpServerTabs';
import {
    McpServer,
    Tag,
    useMcpAutomationProjectConfigurationsByServerIdQuery,
    useMcpIntegrationInstanceConfigurationsByServerIdQuery,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useEffect, useState} from 'react';

import {McpIntegrationInstanceConfigurationWorkflowItemType} from '../mcp-integration-instance-configuration-list/hooks/useMcpIntegrationInstanceConfigurationList';
import McpServerListItem from './McpServerListItem';
import McpServerToolsContent from './McpServerToolsContent';
import useMcpServerList from './hooks/useMcpServerList';

interface McpServerListProps {
    arrivedMcpServerId?: string;
    mcpServers: McpServer[];
    tags?: Tag[];
}

interface McpServerListEntryProps extends Omit<McpServerTabsProps, 'workflowToolCount'> {
    arrived?: boolean;
    tags?: Tag[];
}

const McpServerListEntry = ({arrived = false, tags, ...mcpServerTabsProps}: McpServerListEntryProps) => {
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

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <McpServerListItem
                arrived={arrived}
                mcpServer={mcpServer}
                onSelect={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={tags}
                workflowToolCount={workflowToolCount}
            />

            {sheetOpen && (
                <EmbeddedMcpServerSheet
                    {...mcpServerTabsProps}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                    workflowToolCount={workflowToolCount}
                />
            )}
        </>
    );
};

const McpServerList = ({arrivedMcpServerId, mcpServers, tags}: McpServerListProps) => {
    const {createHandleRefresh, sortedMcpServers} = useMcpServerList(mcpServers);

    return (
        <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            <WorkflowReadOnlyProvider
                value={{
                    useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                }}
            >
                {sortedMcpServers.map((mcpServer) => {
                    const handleRefresh = createHandleRefresh(mcpServer.id!);

                    return (
                        <McpServerListEntry
                            arrived={mcpServer.id !== undefined && String(mcpServer.id) === arrivedMcpServerId}
                            connectContent={
                                <div className="flex-1 space-y-4">
                                    <h2 className="font-semibold text-foreground">Server URL</h2>

                                    <McpServerConfigurationCode
                                        codeSnippet={mcpServer.url || ''}
                                        onRefresh={handleRefresh}
                                    />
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
