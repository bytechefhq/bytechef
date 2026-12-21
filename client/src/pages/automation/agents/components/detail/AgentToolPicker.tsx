import Button from '@/components/Button/Button';
import ComboBox, {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {Label} from '@/components/ui/label';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import McpComponentDialogServerSelectionStep from '@/shared/components/mcp-server/McpComponentDialogServerSelectionStep';

export type AgentToolPickerTabType = 'components' | 'servers';

export interface SelectedMcpServerI {
    slug: string | null;
    title: string;
}

interface AgentToolPickerProps {
    actionName: string;
    componentItems: ComboBoxItemType[];
    componentName: string;
    mcpServersEnabled: boolean;
    onActionNameChange: (actionName: string) => void;
    onComponentNameChange: (componentName: string) => void;
    onMcpServerChange: () => void;
    onMcpServerSelect: (mcpServer: SelectedMcpServerI) => void;
    onTabChange: (tab: AgentToolPickerTabType) => void;
    selectedMcpServer: SelectedMcpServerI | null;
    tab: AgentToolPickerTabType;
    toolItems: ComboBoxItemType[];
}

const AgentToolPicker = ({
    actionName,
    componentItems,
    componentName,
    mcpServersEnabled,
    onActionNameChange,
    onComponentNameChange,
    onMcpServerChange,
    onMcpServerSelect,
    onTabChange,
    selectedMcpServer,
    tab,
    toolItems,
}: AgentToolPickerProps) => {
    if (selectedMcpServer) {
        return (
            <div className="flex items-center justify-between gap-2">
                <span className="truncate font-medium">{selectedMcpServer.title}</span>

                <Button label="Change" onClick={onMcpServerChange} size="sm" type="button" variant="outline" />
            </div>
        );
    }

    const componentFields = (
        <>
            <div className="space-y-1">
                <Label htmlFor="agent-tool-component">Component</Label>

                <ComboBox
                    aria-label="Component"
                    items={componentItems}
                    maxHeight
                    name="agentToolComponent"
                    onChange={(item) => onComponentNameChange(String(item?.value ?? ''))}
                    value={componentName}
                />
            </div>

            <div className="space-y-1">
                <Label htmlFor="agent-tool-name">Tool</Label>

                <ComboBox
                    aria-label="Tool"
                    disabled={!componentName}
                    emptyMessage="No tools for this component."
                    items={toolItems}
                    maxHeight
                    name="agentToolName"
                    onChange={(item) => onActionNameChange(String(item?.value ?? ''))}
                    value={actionName}
                />
            </div>
        </>
    );

    if (!mcpServersEnabled) {
        return componentFields;
    }

    return (
        <Tabs onValueChange={(value) => onTabChange(value as AgentToolPickerTabType)} value={tab}>
            <TabsList className="grid w-full grid-cols-2">
                <TabsTrigger value="components">Components</TabsTrigger>

                <TabsTrigger value="servers">MCP servers</TabsTrigger>
            </TabsList>

            <TabsContent className="mt-4 space-y-4" value="components">
                {componentFields}
            </TabsContent>

            <TabsContent value="servers">
                <McpComponentDialogServerSelectionStep
                    onMcpServerSelect={(_, slug, title) =>
                        onMcpServerSelect({slug, title: slug ? title : 'Custom MCP server'})
                    }
                    open
                />
            </TabsContent>
        </Tabs>
    );
};

export default AgentToolPicker;
