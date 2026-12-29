import Button from '@/components/Button/Button';
import ComboBox from '@/components/ComboBox';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Input} from '@/components/ui/input';
import {Label} from '@/components/ui/label';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/ui/select';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {AiHubToolApprovalRuleMode} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import {useMemo, useState} from 'react';

const OTHER_TOOL_VALUE = '__other_tool__';

const toToolName = (componentName: string, clusterElementName: string) =>
    [componentName, clusterElementName].map((name) => name.replace(/[^A-Za-z0-9_-]/g, '_')).join('_');

export interface NewToolApprovalRuleInputI {
    mode: AiHubToolApprovalRuleMode;
    toolName: string;
}

interface AddToolApprovalRuleDialogProps {
    builtInToolNames: string[];
    existingRuleToolNames: string[];
    onOpenChange: (open: boolean) => void;
    onSubmit: (input: NewToolApprovalRuleInputI) => void;
    open: boolean;
}

const AddToolApprovalRuleDialog = ({
    builtInToolNames,
    existingRuleToolNames,
    onOpenChange,
    onSubmit,
    open,
}: AddToolApprovalRuleDialogProps) => {
    const [componentName, setComponentName] = useState('');
    const [toolName, setToolName] = useState('');
    const [mode, setMode] = useState<AiHubToolApprovalRuleMode>(AiHubToolApprovalRuleMode.Require);

    const otherTool = componentName === OTHER_TOOL_VALUE;

    const {data: componentDefinitions, isLoading: componentDefinitionsLoading} = useGetComponentDefinitionsQuery({});

    const componentVersion = componentDefinitions?.find((definition) => definition.name === componentName)?.version;

    const {data: componentDefinition, isLoading: componentDefinitionLoading} = useGetComponentDefinitionQuery(
        {componentName, componentVersion: componentVersion ?? 1},
        componentVersion !== undefined
    );

    const componentItems = useMemo(
        () => [
            {label: 'Other tool', value: OTHER_TOOL_VALUE},
            ...(componentDefinitions ?? [])
                .filter(
                    (definition) =>
                        definition.name !== MCP_CLIENT_COMPONENT_NAME &&
                        (definition.clusterElementsCount?.TOOLS ?? 0) > 0
                )
                .map((definition) => ({
                    icon: definition.icon,
                    label: definition.title || definition.name,
                    value: definition.name,
                }))
                .sort((left, right) => left.label.localeCompare(right.label)),
        ],
        [componentDefinitions]
    );

    const toolItems = useMemo(
        () =>
            (componentDefinition?.clusterElements ?? [])
                .filter((clusterElement) => clusterElement.type === 'TOOLS')
                .map((clusterElement) => ({
                    label: clusterElement.title || clusterElement.name,
                    value: toToolName(componentName, clusterElement.name),
                })),
        [componentDefinition, componentName]
    );

    const trimmedToolName = toolName.trim();

    let toolNameError: string | undefined;

    if (builtInToolNames.includes(trimmedToolName)) {
        toolNameError = 'This tool is built in. Change its approval on the Built-in tab.';
    } else if (existingRuleToolNames.includes(trimmedToolName)) {
        toolNameError = 'This tool already has a rule. Delete that rule first.';
    }

    const handleSave = () => {
        onSubmit({
            mode,
            toolName: trimmedToolName,
        });
    };

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            <DialogContent>
                <DialogMain>
                    <DialogHeader
                        description="Require approval for a tool that is not built in, or let it run without approval."
                        title="Add rule"
                    />

                    <DialogBody>
                        <fieldset className="flex flex-col gap-4 border-0">
                            <div className="flex flex-col gap-2">
                                <Label>Component</Label>

                                <ComboBox
                                    aria-label="Component"
                                    emptyMessage={componentDefinitionsLoading ? 'Loading…' : 'No component found.'}
                                    items={componentItems}
                                    onChange={(item) => {
                                        setComponentName(item?.value ?? '');
                                        setToolName('');
                                    }}
                                    placeholder="Select a component"
                                    value={componentName}
                                />
                            </div>

                            <div className="flex flex-col gap-2">
                                <Label htmlFor={otherTool ? 'tool-approval-rule-tool-name' : undefined}>
                                    {otherTool ? 'Tool name' : 'Tool'}
                                </Label>

                                {otherTool ? (
                                    <Input
                                        aria-describedby={toolNameError && 'tool-approval-rule-tool-name-error'}
                                        aria-invalid={!!toolNameError}
                                        id="tool-approval-rule-tool-name"
                                        onChange={(event) => setToolName(event.target.value)}
                                        placeholder="createProject"
                                        value={toolName}
                                    />
                                ) : (
                                    <ComboBox
                                        aria-label="Tool"
                                        disabled={!componentName}
                                        emptyMessage={componentDefinitionLoading ? 'Loading…' : 'No tool found.'}
                                        items={toolItems}
                                        onChange={(item) => setToolName(item?.value ?? '')}
                                        placeholder="Select a tool"
                                        value={toolName}
                                    />
                                )}

                                {toolNameError && (
                                    <p
                                        className="text-sm text-content-destructive-primary"
                                        id="tool-approval-rule-tool-name-error"
                                        role="alert"
                                    >
                                        {toolNameError}
                                    </p>
                                )}
                            </div>

                            <div className="flex flex-col gap-2">
                                <Label htmlFor="tool-approval-rule-mode">Approval</Label>

                                <Select
                                    onValueChange={(value) => setMode(value as AiHubToolApprovalRuleMode)}
                                    value={mode}
                                >
                                    <SelectTrigger aria-label="Approval" id="tool-approval-rule-mode">
                                        <SelectValue />
                                    </SelectTrigger>

                                    <SelectContent>
                                        <SelectItem value={AiHubToolApprovalRuleMode.Require}>Required</SelectItem>

                                        <SelectItem value={AiHubToolApprovalRuleMode.Exempt}>Not required</SelectItem>
                                    </SelectContent>
                                </Select>
                            </div>
                        </fieldset>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button disabled={!trimmedToolName || !!toolNameError} label="Save" onClick={handleSave} />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AddToolApprovalRuleDialog;
