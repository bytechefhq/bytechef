import Button from '@/components/Button/Button';
import RequiredMark from '@/components/RequiredMark';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Label} from '@/components/ui/label';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import {ComponentConnection} from '@/shared/middleware/platform/configuration';

import usePropertyScriptCodeEditorDialogRightPanelConnectionsLabel from './hooks/usePropertyScriptCodeEditorDialogRightPanelConnectionsLabel';

export interface PropertyScriptCodeEditorDialogRightPanelConnectionsLabelProps {
    componentConnection: ComponentConnection;
    onRemoveClick: () => void;
}

const PropertyScriptCodeEditorDialogRightPanelConnectionsLabel = ({
    componentConnection,
    onRemoveClick,
}: PropertyScriptCodeEditorDialogRightPanelConnectionsLabelProps) => {
    const {componentDefinition} = usePropertyScriptCodeEditorDialogRightPanelConnectionsLabel({componentConnection});
    const readOnly = useWorkflowEditorReadOnly();

    return (
        <div className="flex items-center justify-between">
            <div className="space-x-1">
                {componentDefinition && (
                    <Label className="gap-0">
                        <span>{componentDefinition?.title}</span>

                        {componentConnection.required && <RequiredMark />}
                    </Label>
                )}

                <Tooltip>
                    <TooltipTrigger>
                        <Label className="text-sm text-muted-foreground">{componentConnection.key}</Label>
                    </TooltipTrigger>

                    <TooltipContent>Workflow Connection Key</TooltipContent>
                </Tooltip>
            </div>

            {!readOnly && (
                <Button
                    className="px-0 text-content-destructive-primary hover:text-content-destructive-primary active:text-content-destructive-primary"
                    label="Remove"
                    onClick={onRemoveClick}
                    size="sm"
                    variant="link"
                />
            )}
        </div>
    );
};

export default PropertyScriptCodeEditorDialogRightPanelConnectionsLabel;
