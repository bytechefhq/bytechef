import Button from '@/components/Button/Button';
import {DialogClose} from '@/components/Dialog';
import LoadingIcon from '@/components/LoadingIcon';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ButtonGroup, ButtonGroupSeparator} from '@/components/ui/button-group';
import {usePropertyScriptCodeEditorDialogToolbar} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/hooks';
import {usePropertyScriptCodeEditorDialogStore} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/stores/usePropertyScriptCodeEditorDialogStore';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import {PanelRightIcon, PlayIcon, SaveIcon, SparklesIcon, SquareIcon, XIcon} from 'lucide-react';
import {useShallow} from 'zustand/react/shallow';

interface PropertyScriptCodeEditorDialogToolbarProps {
    language: string;
    onChange: (value: string | undefined) => void;
    workflowId: string;
    workflowNodeName: string;
}

const PropertyScriptCodeEditorDialogToolbar = ({
    language,
    onChange,
    workflowId,
    workflowNodeName,
}: PropertyScriptCodeEditorDialogToolbarProps) => {
    const {
        copilotEnabled,
        copilotPanelOpen,
        dirty,
        handleCopilotClick,
        handleRunClick,
        handleSaveClick,
        handleStopClick,
        saving,
        scriptIsRunning,
    } = usePropertyScriptCodeEditorDialogToolbar({
        language,
        onChange,
        workflowId,
        workflowNodeName,
    });

    const {rightPanelOpen, setRightPanelOpen} = usePropertyScriptCodeEditorDialogStore(
        useShallow((state) => ({
            rightPanelOpen: state.rightPanelOpen,
            setRightPanelOpen: state.setRightPanelOpen,
        }))
    );

    const readOnly = useWorkflowEditorReadOnly();

    return (
        <div className="flex flex-row items-center justify-between space-y-0 rounded-t-md border-b border-stroke-neutral-primary bg-surface-neutral-primary p-3">
            <span className="text-lg font-semibold">Edit Script</span>

            <div className="flex items-center gap-2">
                {!readOnly && (
                    <ButtonGroup>
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <div>
                                    <Button
                                        aria-label="Save script"
                                        className="rounded-r-none"
                                        disabled={!dirty || saving}
                                        icon={saving ? <LoadingIcon /> : <SaveIcon />}
                                        onClick={handleSaveClick}
                                        size="icon"
                                        type="submit"
                                    />
                                </div>
                            </TooltipTrigger>

                            <TooltipContent>{saving ? 'Saving...' : 'Save current workflow'}</TooltipContent>
                        </Tooltip>

                        <ButtonGroupSeparator className="bg-stroke-brand-secondary" />

                        {!scriptIsRunning && (
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span tabIndex={0}>
                                        <Button
                                            aria-label="Run script"
                                            className="rounded-l-none"
                                            disabled={dirty}
                                            icon={<PlayIcon />}
                                            label="Test"
                                            onClick={handleRunClick}
                                        />
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent>Run the current workflow</TooltipContent>
                            </Tooltip>
                        )}

                        {scriptIsRunning && (
                            <Button
                                icon={<SquareIcon />}
                                label="Stop"
                                onClick={handleStopClick}
                                variant="destructive"
                            />
                        )}
                    </ButtonGroup>
                )}

                <Tooltip>
                    <TooltipTrigger asChild>
                        <Button
                            aria-label={rightPanelOpen ? 'Hide side panel' : 'Show side panel'}
                            icon={<PanelRightIcon />}
                            onClick={() => setRightPanelOpen(!rightPanelOpen)}
                            size="icon"
                            variant="ghost"
                        />
                    </TooltipTrigger>

                    <TooltipContent>{rightPanelOpen ? 'Hide side panel' : 'Show side panel'}</TooltipContent>
                </Tooltip>

                {!readOnly && copilotEnabled && (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Button
                                className="relative [&_svg]:size-5"
                                disabled={copilotPanelOpen}
                                icon={
                                    <>
                                        <SparklesIcon />

                                        <CopilotBetaTag />
                                    </>
                                }
                                onClick={handleCopilotClick}
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>

                        <TooltipContent>Open Copilot panel (Beta)</TooltipContent>
                    </Tooltip>
                )}

                <DialogClose asChild>
                    <Button icon={<XIcon />} size="icon" title="Close" variant="ghost" />
                </DialogClose>
            </div>
        </div>
    );
};

export default PropertyScriptCodeEditorDialogToolbar;
