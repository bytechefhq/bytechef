import {Dialog, DialogContent, DialogTitle} from '@/components/Dialog';
import UnsavedChangesAlertDialog from '@/components/UnsavedChangesAlertDialog';
import {ResizableHandle, ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import PropertyScriptCodeEditorDialogEditor from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogEditor';
import PropertyScriptCodeEditorDialogExecutionOutput from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogExecutionOutput';
import PropertyScriptCodeEditorDialogRightPanel from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanel';
import PropertyScriptCodeEditorDialogToolbar from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogToolbar';
import {usePropertyScriptCodeEditorDialog} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/hooks';
import {usePropertyScriptCodeEditorDialogStore} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/stores/usePropertyScriptCodeEditorDialogStore';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {VisuallyHidden} from 'radix-ui';
import {twMerge} from 'tailwind-merge';

interface PropertyScriptCodeEditorDialogProps {
    language: string;
    onChange: (value: string | undefined) => void;
    onClose?: () => void;
    value?: string;
    workflow: Workflow;
    workflowNodeName: string;
}

const PropertyScriptCodeEditorDialog = ({
    language,
    onChange,
    onClose,
    value,
    workflow,
    workflowNodeName,
}: PropertyScriptCodeEditorDialogProps) => {
    const {
        copilotPanelOpen,
        handleCopilotClose,
        handleOpenChange,
        handleUnsavedChangesAlertDialogCancel,
        handleUnsavedChangesAlertDialogClose,
        unsavedChangesAlertDialogOpen,
    } = usePropertyScriptCodeEditorDialog({onClose, value, workflow, workflowNodeName});

    const rightPanelOpen = usePropertyScriptCodeEditorDialogStore((state) => state.rightPanelOpen);

    return (
        <>
            <Dialog onOpenChange={handleOpenChange} open={true}>
                <DialogContent
                    className={twMerge(
                        'absolute top-3 bottom-4 flex h-auto max-h-none max-w-none translate-x-0 translate-y-0 flex-row gap-0 overflow-hidden border border-stroke-neutral-secondary bg-surface-neutral-secondary p-0 transition-[left,width] duration-300 ease-in-out sm:max-w-none',
                        copilotPanelOpen ? 'left-2 w-[calc(100vw-16px)]' : 'left-16 w-[calc(100vw-80px)]'
                    )}
                    onFocusOutside={(event) => event.preventDefault()}
                    onPointerDownOutside={(event) => event.preventDefault()}
                    size="custom"
                >
                    <VisuallyHidden.Root>
                        <DialogTitle>Edit Script</DialogTitle>
                    </VisuallyHidden.Root>

                    <div className="flex min-w-0 flex-1 flex-col">
                        <PropertyScriptCodeEditorDialogToolbar
                            language={language}
                            onChange={onChange}
                            workflowId={workflow.id!}
                            workflowNodeName={workflowNodeName}
                        />

                        <div className="flex min-h-0 min-w-0 flex-1 p-3">
                            <ResizablePanelGroup className="flex-1" orientation="horizontal">
                                <ResizablePanel id="code-editor-main" minSize={400}>
                                    <ResizablePanelGroup orientation="vertical">
                                        <ResizablePanel
                                            className="rounded-lg bg-surface-neutral-primary"
                                            defaultSize={750}
                                        >
                                            <PropertyScriptCodeEditorDialogEditor
                                                language={language}
                                                workflowId={workflow.id}
                                                workflowNodeName={workflowNodeName}
                                            />
                                        </ResizablePanel>

                                        <ResizableHandle className="bg-transparent aria-[orientation=horizontal]:h-1.5" />

                                        <ResizablePanel
                                            className="rounded-lg bg-surface-neutral-primary"
                                            defaultSize={250}
                                        >
                                            <PropertyScriptCodeEditorDialogExecutionOutput />
                                        </ResizablePanel>
                                    </ResizablePanelGroup>
                                </ResizablePanel>

                                {rightPanelOpen && (
                                    <>
                                        <ResizableHandle
                                            className="w-1.5 bg-transparent"
                                            id="code-editor-right-handle"
                                        />

                                        <ResizablePanel
                                            defaultSize={384}
                                            id="code-editor-right-panel"
                                            maxSize="50%"
                                            minSize={280}
                                        >
                                            <PropertyScriptCodeEditorDialogRightPanel
                                                language={language}
                                                workflow={workflow}
                                                workflowNodeName={workflowNodeName}
                                            />
                                        </ResizablePanel>
                                    </>
                                )}
                            </ResizablePanelGroup>
                        </div>
                    </div>

                    <CopilotPanel
                        className="h-full rounded-r-md border-l border-l-border/50"
                        onClose={handleCopilotClose}
                        open={copilotPanelOpen}
                    />
                </DialogContent>
            </Dialog>

            <UnsavedChangesAlertDialog
                onCancel={handleUnsavedChangesAlertDialogCancel}
                onClose={handleUnsavedChangesAlertDialogClose}
                open={unsavedChangesAlertDialogOpen}
            />
        </>
    );
};

export default PropertyScriptCodeEditorDialog;
