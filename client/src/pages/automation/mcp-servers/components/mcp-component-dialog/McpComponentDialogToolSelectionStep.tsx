import Button from '@/components/Button/Button';
import RequiredMark from '@/components/RequiredMark';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import McpComponentDialogToolForm, {
    McpToolFormChangeHandlerType,
} from '@/pages/platform/mcp-servers/components/McpComponentDialogToolForm';
import McpToolSelectionListSkeleton from '@/pages/platform/mcp-servers/components/McpToolSelectionListSkeleton';
import {SavedToolParametersByNameType} from '@/pages/platform/mcp-servers/hooks/useMcpComponentToolForms';
import ConnectionDialog from '@/shared/components/connection/ConnectionDialog';
import {Connection} from '@/shared/middleware/automation/configuration';
import {McpComponent, McpToolsByComponentIdQuery} from '@/shared/middleware/graphql';
import {ClusterElementDefinitionBasic, ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {PlusIcon} from 'lucide-react';
import {useState} from 'react';

import useMcpComponentDialogToolSelectionStep, {SelectedToolType} from './hooks/useMcpComponentDialogToolSelectionStep';

interface ToolSelectionStepProps {
    aiValuesByTool: Record<string, Record<string, string>>;
    catalogEntrySlug?: string | null;
    catalogMode?: boolean;
    connectionRequired?: boolean;
    onToolFormChange: McpToolFormChangeHandlerType;
    savedParametersByToolName: SavedToolParametersByNameType;
    open: boolean;
    mcpComponent?: McpComponent;
    mcpServerId: string;
    selectedComponent: ComponentDefinitionBasic | null;
    selectedTools: SelectedToolType[];
    selectedConnection: Connection | null;
    onToolsChange: (tools: SelectedToolType[]) => void;
    onConnectionChange: (connection: Connection | null) => void;
    existingTools?: McpToolsByComponentIdQuery;
}

const McpComponentDialogToolSelectionStep = ({
    aiValuesByTool,
    catalogEntrySlug,
    catalogMode = false,
    connectionRequired = false,
    existingTools,
    mcpComponent,
    mcpServerId,
    onConnectionChange,
    onToolFormChange,
    onToolsChange,
    open,
    savedParametersByToolName,
    selectedComponent,
    selectedConnection,
    selectedTools,
}: ToolSelectionStepProps) => {
    const [showCreateConnection, setShowCreateConnection] = useState(false);

    const {
        allToolsSelected,
        componentDefinition,
        connections,
        currentWorkspaceId,
        handleSelectAllTools,
        handleToolToggle,
        isLoadingComponentDefinition,
        isLoadingConnections,
        refetchConnections,
        selectAllCheckboxRef,
        toolElements,
        toolsProviderElement,
    } = useMcpComponentDialogToolSelectionStep({
        catalogEntrySlug,
        existingTools,
        mcpComponent,
        onConnectionChange,
        onToolsChange,
        open,
        preselectSingleTool: catalogMode,
        selectedComponent,
        selectedTools,
    });

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({connectionDefinitions: true});

    const connectionTagsQueryResult = useGetConnectionTagsQuery();

    const renderToolForm = (tool: ClusterElementDefinitionBasic) => (
        <McpComponentDialogToolForm
            aiValues={aiValuesByTool[tool.name]}
            componentName={tool.componentName}
            componentVersion={tool.componentVersion}
            connectionId={selectedConnection?.id?.toString()}
            connectionRequired={componentDefinition?.connectionRequired ?? true}
            isNew={!savedParametersByToolName.has(tool.name)}
            mcpServerId={mcpServerId}
            onFormChange={onToolFormChange}
            savedParameters={savedParametersByToolName.get(tool.name)}
            toolName={tool.name}
        />
    );

    return (
        <div className="space-y-4 py-4">
            <div className="space-y-2">
                <Label className="gap-0 text-sm font-medium" htmlFor="connection-select">
                    Connection
                    {connectionRequired && <RequiredMark />}
                </Label>

                <div className="flex items-center gap-2">
                    <Select
                        onValueChange={(value) => {
                            if (value === 'no-connection') {
                                onConnectionChange(null);
                            } else {
                                const connection = connections.find((conn) => conn.id?.toString() === value);
                                onConnectionChange(connection || null);
                            }
                        }}
                        value={selectedConnection?.id?.toString() ?? ''}
                    >
                        <SelectTrigger className="flex-1" id="connection-select">
                            <SelectValue placeholder="Select..." />
                        </SelectTrigger>

                        <SelectContent>
                            {!connectionRequired && <SelectItem value="no-connection">No connection</SelectItem>}

                            {isLoadingConnections && (
                                <SelectItem disabled value="loading">
                                    Loading connections...
                                </SelectItem>
                            )}

                            {!isLoadingConnections && connections.length === 0 && (
                                <SelectItem disabled value="none">
                                    No connections yet. Use + to create one.
                                </SelectItem>
                            )}

                            {!isLoadingConnections &&
                                connections.map((connection) => (
                                    <SelectItem
                                        key={connection.id}
                                        value={connection.id?.toString() || 'no-connection'}
                                    >
                                        {connection.name}
                                    </SelectItem>
                                ))}
                        </SelectContent>
                    </Select>

                    <Button
                        aria-label="Create new connection"
                        disabled={!selectedComponent}
                        icon={<PlusIcon />}
                        onClick={() => setShowCreateConnection(true)}
                        size="icon"
                        title="Create new connection"
                        variant="outline"
                    />
                </div>
            </div>

            {showCreateConnection && componentDefinition && componentDefinitions && currentWorkspaceId != null && (
                <ConnectionDialog
                    componentDefinition={componentDefinition}
                    componentDefinitions={componentDefinitions}
                    connectionTagsQueryKey={ConnectionKeys.connectionTags}
                    connectionsQueryKey={ConnectionKeys.connections}
                    initialPrefillValue={catalogEntrySlug ?? undefined}
                    onClose={() => setShowCreateConnection(false)}
                    onConnectionCreate={async (newConnectionId) => {
                        const {data: refreshedConnections} = await refetchConnections();

                        const createdConnection = (refreshedConnections ?? []).find(
                            (connection) => connection.id === newConnectionId
                        );

                        if (createdConnection) {
                            onConnectionChange(createdConnection);
                        }

                        setShowCreateConnection(false);
                    }}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={() => connectionTagsQueryResult}
                />
            )}

            {isLoadingComponentDefinition ? (
                <McpToolSelectionListSkeleton showHeading />
            ) : toolElements.length === 0 ? (
                <div className="py-8 text-center text-muted-foreground">No tools available for this component.</div>
            ) : toolsProviderElement ? (
                selectedTools.some((selectedTool) => selectedTool.name === toolsProviderElement.name) && (
                    <fieldset
                        aria-label={`${toolsProviderElement.title || toolsProviderElement.name} settings`}
                        className="border-0 p-0"
                    >
                        {renderToolForm(toolsProviderElement)}
                    </fieldset>
                )
            ) : (
                <>
                    <p className="mt-6 text-sm font-medium">Tools</p>

                    <div className="flex items-center space-x-3">
                        <Checkbox
                            checked={allToolsSelected}
                            id="select-all-tools"
                            onCheckedChange={(checked) => handleSelectAllTools(checked as boolean)}
                            ref={selectAllCheckboxRef}
                        />

                        <label className="cursor-pointer text-sm leading-none font-medium" htmlFor="select-all-tools">
                            Select All Tools ({toolElements.length})
                        </label>
                    </div>

                    <div className="divide-y">
                        {toolElements.map((tool) => {
                            const isSelected = selectedTools.some((selectedTool) => selectedTool.name === tool.name);

                            return (
                                <div key={tool.name}>
                                    <div className="flex items-center space-x-3 py-3 hover:bg-surface-neutral-primary-hover">
                                        <Checkbox
                                            checked={isSelected}
                                            id={tool.name}
                                            onCheckedChange={(checked) => handleToolToggle(tool, checked as boolean)}
                                        />

                                        <div className="flex-1">
                                            <label className="cursor-pointer text-sm font-medium" htmlFor={tool.name}>
                                                {tool.title || tool.name}
                                            </label>

                                            {tool.description && (
                                                <p className="mt-1 text-sm text-muted-foreground">{tool.description}</p>
                                            )}
                                        </div>
                                    </div>

                                    {isSelected && (
                                        <fieldset
                                            aria-label={`${tool.title || tool.name} settings`}
                                            className="mb-3 ml-7 rounded-md border p-3"
                                        >
                                            {renderToolForm(tool)}
                                        </fieldset>
                                    )}
                                </div>
                            );
                        })}
                    </div>
                </>
            )}
        </div>
    );
};

export default McpComponentDialogToolSelectionStep;
