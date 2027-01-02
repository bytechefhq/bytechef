import Button from '@/components/Button/Button';
import AgentMcpToolPermissions from '@/pages/automation/agents/components/detail/AgentMcpToolPermissions';
import AgentSection from '@/pages/automation/agents/components/detail/AgentSection';
import AgentToolPicker, {
    AgentToolPickerTabType,
    SelectedMcpServerI,
} from '@/pages/automation/agents/components/detail/AgentToolPicker';
import AgentToolRow from '@/pages/automation/agents/components/detail/AgentToolRow';
import fillEmptyToolInputs from '@/pages/automation/agents/utils/fillEmptyToolInputs';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useMcpToolSeeding from '@/pages/platform/mcp-servers/hooks/useMcpToolSeeding';
import {isEmptyToolValue} from '@/pages/platform/mcp-servers/utils/mcpToolAiFill';
import notifyToolSeedingFailure from '@/pages/platform/mcp-servers/utils/notifyToolSeedingFailure';
import ComponentConfigDialog from '@/shared/components/component-config/ComponentConfigDialog';
import {CUSTOM_MCP_SERVER_ID} from '@/shared/components/mcp-server/hooks/useMcpComponentDialogServerSelectionStep';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import matchesMcpServerUrl from '@/shared/components/mcp-server/utils/matchesMcpServerUrl';
import {
    MCP_CLIENT_COMPONENT_NAME,
    MCP_CLIENT_TOOLS_NAME,
    isMcpServerTools,
} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {getNewMcpToolPermissions, isMcpPermissionsMode} from '@/shared/components/mcp-server/utils/mcpToolPermissions';
import {Connection} from '@/shared/middleware/automation/configuration';
import {
    AiAgentElement,
    useAddAiAgentElementMutation,
    useDeleteAiAgentElementMutation,
    useUpdateAiAgentElementMutation,
} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetRootComponentClusterElementDefinitions} from '@/shared/queries/platform/clusterElementDefinitions.queries';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {toast} from 'sonner';

interface AgentToolsCardProps {
    agentId: string;
    elements: AiAgentElement[];
}

const SKILLS_TOOL_NAME = 'skillsTool';

const AgentToolsCard = ({agentId, elements}: AgentToolsCardProps) => {
    const [open, setOpen] = useState(false);
    const [componentName, setComponentName] = useState('');
    const [actionName, setActionName] = useState('');
    const [configuredElement, setConfiguredElement] = useState<AiAgentElement | null>(null);
    const [isAwaitingSeeding, setIsAwaitingSeeding] = useState(false);
    const [pickerTab, setPickerTab] = useState<AgentToolPickerTabType>('components');
    const [selectedMcpServer, setSelectedMcpServer] = useState<SelectedMcpServerI | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {catalogEntries, isMcpServerToolsTabEnabled} = useMcpServerCatalogTab();

    const toolElements = elements.filter((element) => element.kind === 'TOOL');

    const {data: components = []} = useGetComponentDefinitionsQuery({actionDefinitions: true}, open);

    const {data: agentTools = [], isLoading: agentToolsLoading} = useGetRootComponentClusterElementDefinitions(
        {clusterElementType: 'tools', rootComponentName: 'aiAgent', rootComponentVersion: 1},
        open || configuredElement != null
    );

    const toolComponentNames = useMemo(() => new Set(agentTools.map((tool) => tool.componentName)), [agentTools]);

    const toolComponents = useMemo(
        () => components.filter((component) => toolComponentNames.has(component.name) && !component.clusterRoot),
        [components, toolComponentNames]
    );

    const selectedComponent = toolComponents.find((component) => component.name === componentName);

    const selectableTools = useMemo(
        () =>
            agentTools.filter(
                (tool) =>
                    tool.componentName === componentName &&
                    tool.componentVersion === selectedComponent?.version &&
                    tool.name !== SKILLS_TOOL_NAME
            ),
        [agentTools, componentName, selectedComponent?.version]
    );

    const componentItems = useMemo(
        () =>
            toolComponents
                .filter((component) => !isMcpServerToolsTabEnabled || component.name !== MCP_CLIENT_COMPONENT_NAME)
                .map((component) => ({
                    icon: component.icon,
                    label: component.title || component.name,
                    value: component.name,
                })),
        [isMcpServerToolsTabEnabled, toolComponents]
    );

    const catalogEntryUrl = selectedMcpServer?.slug
        ? catalogEntries.find((catalogEntry) => catalogEntry.slug === selectedMcpServer.slug)?.url
        : undefined;

    const connectionFilter = useMemo(
        () =>
            catalogEntryUrl
                ? (connection: Connection) => matchesMcpServerUrl(catalogEntryUrl, connection.connectionParameters?.url)
                : undefined,
        [catalogEntryUrl]
    );

    const toolItems = useMemo(
        () =>
            selectableTools.map((tool) => ({
                description: tool.description,
                label: tool.title || tool.name,
                value: tool.name,
            })),
        [selectableTools]
    );

    const editedComponentName = open ? componentName : String(configuredElement?.parameters?.componentName ?? '');
    const editedComponentVersion = open
        ? selectedComponent?.version
        : Number(configuredElement?.parameters?.componentVersion ?? 1);
    const editedToolName = open ? actionName : String(configuredElement?.parameters?.actionName ?? '');

    const mcpServerToolsEdited = isMcpServerTools(editedComponentName, editedToolName);

    const configuredElementGated =
        !!configuredElement?.parameters?.requiresApproval &&
        elements.some((element) => element.kind === 'APPROVAL_GATE');

    const editedTool = agentTools.find(
        (tool) =>
            tool.componentName === editedComponentName &&
            tool.componentVersion === editedComponentVersion &&
            tool.name === editedToolName
    );

    const {aiValuesByTool, getFailedSeedKeys, waitForSeeding} = useMcpToolSeeding({
        componentName: editedComponentName,
        componentVersion: editedTool?.componentVersion ?? 1,
        newToolNames: editedTool && !editedTool.toolsProvider ? [editedToolName] : [],
        seedOptionsInputs: true,
    });

    const queryClient = useQueryClient();

    const resetSelection = () => {
        setSelectedMcpServer(null);
        setComponentName('');
        setActionName('');
    };

    const closeAddDialog = () => {
        setOpen(false);
        setPickerTab('components');
        resetSelection();
    };

    const addAiAgentElementMutation = useAddAiAgentElementMutation({
        onError: (error) => toast.error(error instanceof Error ? error.message : 'Failed to add the tool.'),
        onSuccess: () => {
            invalidateAgentQueries(queryClient);

            closeAddDialog();
        },
    });

    const deleteAiAgentElementMutation = useDeleteAiAgentElementMutation({
        onError: (error) => toast.error(error instanceof Error ? error.message : 'Failed to remove the tool.'),
        onSuccess: () => invalidateAgentQueries(queryClient),
    });

    const updateAiAgentElementMutation = useUpdateAiAgentElementMutation({
        onError: (error) => toast.error(error instanceof Error ? error.message : 'Failed to update the tool.'),
        onSuccess: () => invalidateAgentQueries(queryClient),
    });

    const getToolInputs = async (inputs: Record<string, unknown>): Promise<Record<string, unknown>> => {
        const isSeeded = !!aiValuesByTool[editedToolName];

        setIsAwaitingSeeding(true);

        let seededValuesByTool: Record<string, Record<string, string>>;

        try {
            seededValuesByTool = await waitForSeeding();
        } finally {
            setIsAwaitingSeeding(false);
        }

        notifyToolSeedingFailure({
            failedCount: getFailedSeedKeys().length,
            failedNames: getFailedSeedKeys().map(() => editedTool?.title || editedToolName),
            toolLabel: 'tool',
        });

        return isSeeded ? inputs : fillEmptyToolInputs(inputs, seededValuesByTool[editedToolName]);
    };

    const isBusy = updateAiAgentElementMutation.isPending;

    const handleRequiresApprovalToggle = (element: AiAgentElement, checked: boolean) => {
        const parameters = {...(element.parameters ?? {})} as Record<string, unknown>;

        if (checked) {
            parameters.requiresApproval = true;
        } else {
            delete parameters.requiresApproval;
        }

        updateAiAgentElementMutation.mutate({input: {id: element.id, parameters}});
    };

    const handleComponentChange = (value: string) => {
        setComponentName(value);
        setActionName('');
    };

    const handleMcpServerSelect = (mcpServer: SelectedMcpServerI) => {
        setSelectedMcpServer(mcpServer);
        setComponentName(MCP_CLIENT_COMPONENT_NAME);
        setActionName(MCP_CLIENT_TOOLS_NAME);
    };

    const handlePickerTabChange = (tab: AgentToolPickerTabType) => {
        setPickerTab(tab);
        resetSelection();
    };

    const handleSave = async ({
        connectionId,
        parameters,
    }: {
        connectionId: string | null;
        parameters: Record<string, unknown>;
    }) => {
        if (!selectedComponent || !actionName) {
            return;
        }

        const toolInputs = await getToolInputs(parameters);

        addAiAgentElementMutation.mutate({
            input: {
                agentId,
                connectionId,
                kind: 'TOOL',
                parameters: {
                    actionName,
                    componentName: selectedComponent.name,
                    componentVersion: selectedComponent.version,
                    parameters: toolInputs,
                },
            },
        });
    };

    return (
        <AgentSection
            action={
                <Button
                    icon={<PlusIcon />}
                    label="Add tool"
                    onClick={() => setOpen(true)}
                    size="sm"
                    variant="outline"
                />
            }
            title="Tools"
        >
            {toolElements.length === 0 ? (
                <p className="text-sm text-muted-foreground">No tools added yet.</p>
            ) : (
                <ul className="space-y-2">
                    {toolElements.map((element) => (
                        <AgentToolRow
                            element={element}
                            isBusy={isBusy}
                            key={element.id}
                            onConfigure={setConfiguredElement}
                            onDelete={(deletedElement) => deleteAiAgentElementMutation.mutate({id: deletedElement.id})}
                            onRequiresApprovalToggle={handleRequiresApprovalToggle}
                        />
                    ))}
                </ul>
            )}

            {open && currentWorkspaceId != null && (
                <ComponentConfigDialog
                    callerOffered
                    connectionFilter={connectionFilter}
                    connectionPrefillValue={selectedMcpServer?.slug ?? undefined}
                    connectionRequired={!!selectedMcpServer}
                    description="Choose a component and tool, then set the connection and properties it uses."
                    initialValues={{
                        parameters: mcpServerToolsEdited
                            ? getNewMcpToolPermissions(true)
                            : fillEmptyToolInputs({}, aiValuesByTool[actionName]),
                    }}
                    onClose={closeAddDialog}
                    onSubmit={handleSave}
                    open
                    pending={addAiAgentElementMutation.isPending || isAwaitingSeeding}
                    picker={
                        <AgentToolPicker
                            actionName={actionName}
                            componentItems={componentItems}
                            componentName={componentName}
                            mcpServersEnabled={isMcpServerToolsTabEnabled}
                            onActionNameChange={setActionName}
                            onComponentNameChange={handleComponentChange}
                            onMcpServerChange={resetSelection}
                            onMcpServerSelect={handleMcpServerSelect}
                            onTabChange={handlePickerTabChange}
                            selectedMcpServer={selectedMcpServer}
                            tab={pickerTab}
                            toolItems={toolItems}
                        />
                    }
                    renderProperties={
                        mcpServerToolsEdited
                            ? (props) => <AgentMcpToolPermissions agentId={agentId} isNew {...props} />
                            : undefined
                    }
                    selectionKey={selectedMcpServer ? (selectedMcpServer.slug ?? CUSTOM_MCP_SERVER_ID) : undefined}
                    size={isMcpServerToolsTabEnabled ? 'lg' : 'md'}
                    submitLabel="Add"
                    target={
                        selectedComponent && actionName
                            ? {
                                  clusterElementName: actionName,
                                  componentName: selectedComponent.name,
                                  componentVersion: selectedComponent.version,
                                  title: selectedComponent.title || selectedComponent.name,
                              }
                            : null
                    }
                    title="Add Tool"
                    workspaceId={Number(currentWorkspaceId)}
                />
            )}

            {configuredElement && currentWorkspaceId != null && (
                <ComponentConfigDialog
                    callerOffered
                    initialValues={{
                        connectionId: configuredElement.connectionId ?? null,
                        parameters: fillEmptyToolInputs(
                            (configuredElement.parameters?.parameters ?? {}) as Record<string, unknown>,
                            aiValuesByTool[editedToolName]
                        ),
                    }}
                    onClose={() => setConfiguredElement(null)}
                    onSubmit={async ({connectionId: nextConnectionId, parameters}) => {
                        const elementParameters = {...(configuredElement.parameters ?? {})} as Record<string, unknown>;

                        const toolInputs = await getToolInputs(parameters);

                        elementParameters.parameters = toolInputs;

                        if (mcpServerToolsEdited && isMcpPermissionsMode(toolInputs)) {
                            delete elementParameters.requiresApproval;
                        }

                        if (Array.isArray(elementParameters.modelFilledInputs)) {
                            elementParameters.modelFilledInputs = elementParameters.modelFilledInputs.filter(
                                (inputName: string) => isEmptyToolValue(toolInputs[inputName])
                            );
                        }

                        await updateAiAgentElementMutation.mutateAsync({
                            input: {
                                connectionId: nextConnectionId,
                                id: configuredElement.id,
                                parameters: elementParameters,
                            },
                        });

                        setConfiguredElement(null);
                    }}
                    open
                    pending={updateAiAgentElementMutation.isPending || isAwaitingSeeding}
                    renderProperties={
                        mcpServerToolsEdited
                            ? (props) => (
                                  <AgentMcpToolPermissions
                                      agentId={agentId}
                                      gated={configuredElementGated}
                                      {...props}
                                  />
                              )
                            : undefined
                    }
                    target={{
                        clusterElementName: String(configuredElement.parameters?.actionName ?? ''),
                        componentName: String(configuredElement.parameters?.componentName ?? ''),
                        componentVersion: Number(configuredElement.parameters?.componentVersion ?? 1),
                        title: agentToolsLoading ? 'tool' : editedTool?.title,
                    }}
                    workspaceId={Number(currentWorkspaceId)}
                />
            )}
        </AgentSection>
    );
};

export default AgentToolsCard;
