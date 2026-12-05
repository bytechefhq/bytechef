import {Checkbox} from '@/components/ui/checkbox';
import McpComponentDialogToolForm, {
    McpToolFormChangeHandlerType,
} from '@/pages/platform/mcp-servers/components/McpComponentDialogToolForm';
import McpToolSelectionListSkeleton from '@/pages/platform/mcp-servers/components/McpToolSelectionListSkeleton';
import {SavedToolParametersByNameType} from '@/pages/platform/mcp-servers/hooks/useMcpComponentToolForms';
import {ComponentDefinition, EmbeddedMcpToolsByComponentIdQuery} from '@/shared/middleware/graphql';

import useMcpComponentDialogToolSelectionStep, {SelectedToolI} from './hooks/useMcpComponentDialogToolSelectionStep';

interface ToolSelectionStepProps {
    aiValuesByTool: Record<string, Record<string, string>>;
    connectionId?: string | null;
    existingTools?: EmbeddedMcpToolsByComponentIdQuery;
    mcpServerId: string;
    onToolFormChange: McpToolFormChangeHandlerType;
    savedParametersByToolName: SavedToolParametersByNameType;
    onToolsChange: (tools: SelectedToolI[]) => void;
    selectedComponent: ComponentDefinition | null;
    selectedTools: SelectedToolI[];
}

const McpComponentDialogToolSelectionStep = ({
    aiValuesByTool,
    connectionId,
    existingTools,
    mcpServerId,
    onToolFormChange,
    onToolsChange,
    savedParametersByToolName,
    selectedComponent,
    selectedTools,
}: ToolSelectionStepProps) => {
    const {
        allToolsSelected,
        componentDefinition,
        handleSelectAllTools,
        handleToolToggle,
        isLoadingComponentDefinition,
        selectAllCheckboxRef,
        toolElements,
    } = useMcpComponentDialogToolSelectionStep({
        existingTools,
        onToolsChange,
        selectedComponent,
        selectedTools,
    });

    return (
        <div className="space-y-4 py-4">
            {isLoadingComponentDefinition ? (
                <McpToolSelectionListSkeleton />
            ) : toolElements.length === 0 ? (
                <div className="py-8 text-center text-muted-foreground">No tools available for this component.</div>
            ) : (
                <>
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

                                            {tool.toolsProvider && (
                                                <p className="mt-1 text-sm text-content-warning-primary">
                                                    Connected users cannot use this tool, so MCP clients do not see it.
                                                </p>
                                            )}
                                        </div>
                                    </div>

                                    {isSelected && (
                                        <fieldset
                                            aria-label={`${tool.title || tool.name} settings`}
                                            className="mb-3 ml-7 rounded-md border p-3"
                                        >
                                            <McpComponentDialogToolForm
                                                aiValues={aiValuesByTool[tool.name]}
                                                componentName={tool.componentName}
                                                componentVersion={tool.componentVersion}
                                                connectionId={connectionId}
                                                connectionRequired={componentDefinition?.connectionRequired ?? true}
                                                isNew={!savedParametersByToolName.has(tool.name)}
                                                mcpServerId={mcpServerId}
                                                onFormChange={onToolFormChange}
                                                savedParameters={savedParametersByToolName.get(tool.name)}
                                                toolName={tool.name}
                                            />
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
