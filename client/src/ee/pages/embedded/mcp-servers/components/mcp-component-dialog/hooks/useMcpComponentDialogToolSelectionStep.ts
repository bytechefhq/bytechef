import {ComponentDefinition, EmbeddedMcpToolsByComponentIdQuery, McpTool} from '@/shared/middleware/graphql';
import {ClusterElementDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useEffect, useMemo, useRef} from 'react';

export interface SelectedToolI {
    componentName: string;
    componentVersion: number;
    description?: string;
    name: string;
    title?: string;
}

const useMcpComponentDialogToolSelectionStep = ({
    existingTools,
    onToolsChange,
    selectedComponent,
    selectedTools,
}: {
    existingTools?: EmbeddedMcpToolsByComponentIdQuery;
    onToolsChange: (tools: SelectedToolI[]) => void;
    selectedComponent: ComponentDefinition | null;
    selectedTools: SelectedToolI[];
}) => {
    const selectAllCheckboxRef = useRef<HTMLButtonElement>(null);

    const {data: componentDefinition, isLoading: isLoadingComponentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: selectedComponent?.name || '',
            componentVersion: selectedComponent?.version || 1,
        },
        !!selectedComponent
    );

    const existingToolNames = useMemo(
        () =>
            new Set(
                (existingTools?.embeddedMcpToolsByComponentId ?? [])
                    .filter((existingTool) => existingTool != null)
                    .map((existingTool) => existingTool!.name)
            ),
        [existingTools]
    );

    const toolElements = useMemo(
        () =>
            componentDefinition?.clusterElements?.filter(
                (element) => element.type === 'TOOLS' && (!element.toolsProvider || existingToolNames.has(element.name))
            ) || [],
        [componentDefinition?.clusterElements, existingToolNames]
    );

    const handleToolToggle = (tool: ClusterElementDefinitionBasic, checked: boolean) => {
        if (checked) {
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
        } else {
            onToolsChange(selectedTools.filter((selectedTool) => selectedTool.name !== tool.name));
        }
    };

    const handleSelectAllTools = (checked: boolean) => {
        if (checked) {
            const allTools = toolElements.map((tool) => ({
                componentName: tool.componentName,
                componentVersion: tool.componentVersion,
                description: tool.description,
                name: tool.name,
                title: tool.title,
            }));

            onToolsChange(allTools);
        } else {
            onToolsChange([]);
        }
    };

    const allToolsSelected = toolElements.length > 0 && selectedTools.length === toolElements.length;
    const someToolsSelected = selectedTools.length > 0 && selectedTools.length < toolElements.length;

    useEffect(() => {
        if (selectAllCheckboxRef.current) {
            const checkboxElement = selectAllCheckboxRef.current.querySelector(
                'input[type="checkbox"]'
            ) as HTMLInputElement;

            if (checkboxElement) {
                checkboxElement.indeterminate = someToolsSelected;
            }
        }
    }, [someToolsSelected]);

    useEffect(() => {
        if (
            existingTools?.embeddedMcpToolsByComponentId &&
            existingTools?.embeddedMcpToolsByComponentId?.length > 0 &&
            toolElements.length > 0
        ) {
            const preSelectedTools = existingTools.embeddedMcpToolsByComponentId
                .map((existingTool: McpTool | null) => {
                    const toolElement = toolElements.find((tool) => tool.name === existingTool!.name);

                    if (toolElement) {
                        return {
                            componentName: toolElement.componentName,
                            componentVersion: toolElement.componentVersion,
                            description: toolElement.description,
                            name: existingTool!.name,
                            title: toolElement.title,
                        };
                    }

                    return null;
                })
                .filter(Boolean) as SelectedToolI[];

            onToolsChange(preSelectedTools);
        }
    }, [existingTools, toolElements, onToolsChange]);

    return {
        allToolsSelected,
        componentDefinition,
        handleSelectAllTools,
        handleToolToggle,
        isLoadingComponentDefinition,
        selectAllCheckboxRef,
        someToolsSelected,
        toolElements,
    };
};

export default useMcpComponentDialogToolSelectionStep;
