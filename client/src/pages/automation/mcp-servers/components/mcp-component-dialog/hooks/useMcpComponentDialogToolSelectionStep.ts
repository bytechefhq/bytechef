import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {Connection} from '@/shared/middleware/automation/configuration';
import {McpComponent, McpToolsByComponentIdQuery} from '@/shared/middleware/graphql';
import {ClusterElementDefinitionBasic, ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useMemo, useRef} from 'react';

export type SelectedToolType = {
    name: string;
    componentName: string;
    componentVersion: number;
    title?: string;
    description?: string;
};

const normalizeServerUrl = (url?: string) => url?.trim().replace(/\/+$/, '');

interface UseMcpComponentDialogToolSelectionStepProps {
    catalogEntrySlug?: string | null;
    open: boolean;
    mcpComponent?: McpComponent;
    selectedComponent: ComponentDefinitionBasic | null;
    selectedTools: SelectedToolType[];
    onToolsChange: (tools: SelectedToolType[]) => void;
    onConnectionChange: (connection: Connection | null) => void;
    existingTools?: McpToolsByComponentIdQuery;
    preselectSingleTool?: boolean;
}

const useMcpComponentDialogToolSelectionStep = ({
    catalogEntrySlug,
    existingTools,
    mcpComponent,
    onConnectionChange,
    onToolsChange,
    open,
    preselectSingleTool = false,
    selectedComponent,
    selectedTools,
}: UseMcpComponentDialogToolSelectionStepProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const selectAllCheckboxRef = useRef<HTMLButtonElement>(null);

    const {data: componentDefinition, isLoading: isLoadingComponentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: selectedComponent?.name || '',
            componentVersion: selectedComponent?.version || 1,
        },
        !!selectedComponent
    );

    const {catalogEntries} = useMcpServerCatalogTab();

    const {
        data: workspaceConnections,
        isLoading: isLoadingConnections,
        refetch: refetchConnections,
    } = useGetWorkspaceConnectionsQuery(
        {
            componentName: selectedComponent?.name,
            connectionVersion: componentDefinition?.connection?.version,
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
        },
        open && !!currentWorkspaceId && !!selectedComponent && !!componentDefinition
    );

    const catalogEntryUrl = catalogEntrySlug
        ? catalogEntries.find((catalogEntry) => catalogEntry.slug === catalogEntrySlug)?.url
        : undefined;

    const connections = useMemo(() => {
        const allConnections = workspaceConnections || [];

        if (!catalogEntryUrl) {
            return allConnections;
        }

        const normalizedCatalogEntryUrl = normalizeServerUrl(catalogEntryUrl);

        return allConnections.filter(
            (connection) => normalizeServerUrl(connection.connectionParameters?.url) === normalizedCatalogEntryUrl
        );
    }, [catalogEntryUrl, workspaceConnections]);

    const toolElements = useMemo(
        () => componentDefinition?.clusterElements?.filter((element) => element.type === 'TOOLS') || [],
        [componentDefinition?.clusterElements]
    );

    const toolsProviderElement =
        toolElements.length === 1 && toolElements[0].toolsProvider ? toolElements[0] : undefined;

    const handleToolToggle = (tool: ClusterElementDefinitionBasic, checked: boolean) => {
        if (!checked) {
            onToolsChange(selectedTools.filter((selectedTool) => selectedTool.name !== tool.name));

            return;
        }

        onToolsChange([
            ...selectedTools,
            {
                componentName: tool.componentName,
                componentVersion: tool.componentVersion,
                description: tool.description,
                name: tool.name,
                title: tool.title,
            },
        ]);
    };

    const handleSelectAllTools = (checked: boolean) => {
        if (!checked) {
            onToolsChange([]);

            return;
        }

        const allTools = toolElements.map((tool) => ({
            componentName: tool.componentName,
            componentVersion: tool.componentVersion,
            description: tool.description,
            name: tool.name,
            title: tool.title,
        }));

        onToolsChange(allTools);
    };

    const allToolsSelected = toolElements.length > 0 && selectedTools.length === toolElements.length;
    const someToolsSelected = selectedTools.length > 0 && selectedTools.length < toolElements.length;

    useEffect(() => {
        if (!selectAllCheckboxRef.current) {
            return;
        }

        const checkboxElement = selectAllCheckboxRef.current.querySelector(
            'input[type="checkbox"]'
        ) as HTMLInputElement;

        if (checkboxElement) {
            checkboxElement.indeterminate = someToolsSelected;
        }
    }, [someToolsSelected]);

    const hasExistingToolsAndElements =
        existingTools?.mcpToolsByComponentId &&
        existingTools?.mcpToolsByComponentId?.length > 0 &&
        toolElements.length > 0;

    useEffect(() => {
        if (!hasExistingToolsAndElements) {
            return;
        }

        const validExistingTools = existingTools.mcpToolsByComponentId!.filter(
            (existingTool): existingTool is NonNullable<typeof existingTool> => existingTool !== null
        );

        const matchedTools = validExistingTools.map((existingTool) => {
            const toolElement = toolElements.find((tool) => tool.name === existingTool.name);

            if (!toolElement) {
                return null;
            }

            return {
                componentName: toolElement.componentName,
                componentVersion: toolElement.componentVersion,
                description: toolElement.description,
                name: existingTool.name,
                title: toolElement.title,
            };
        });

        const preSelectedTools = matchedTools.filter(Boolean) as SelectedToolType[];

        onToolsChange(preSelectedTools);
    }, [existingTools?.mcpToolsByComponentId, hasExistingToolsAndElements, onToolsChange, toolElements]);

    useEffect(() => {
        if (
            (!preselectSingleTool && !toolsProviderElement) ||
            mcpComponent ||
            toolElements.length !== 1 ||
            selectedTools.length > 0
        ) {
            return;
        }

        const [singleToolElement] = toolElements;

        onToolsChange([
            {
                componentName: singleToolElement.componentName,
                componentVersion: singleToolElement.componentVersion,
                description: singleToolElement.description,
                name: singleToolElement.name,
                title: singleToolElement.title,
            },
        ]);
    }, [mcpComponent, onToolsChange, preselectSingleTool, selectedTools.length, toolElements, toolsProviderElement]);

    useEffect(() => {
        if (!mcpComponent || connections.length === 0) {
            return;
        }

        const existingConnection = connections.find(
            (connection) => connection.id?.toString() === mcpComponent.connectionId?.toString()
        );

        if (existingConnection) {
            onConnectionChange(existingConnection);
        }
    }, [mcpComponent, connections, onConnectionChange]);

    return {
        allToolsSelected,
        componentDefinition,
        connections,
        currentEnvironmentId,
        currentWorkspaceId,
        handleSelectAllTools,
        handleToolToggle,
        isLoadingComponentDefinition,
        isLoadingConnections,
        refetchConnections,
        selectAllCheckboxRef,
        someToolsSelected,
        toolElements,
        toolsProviderElement,
    };
};

export default useMcpComponentDialogToolSelectionStep;
