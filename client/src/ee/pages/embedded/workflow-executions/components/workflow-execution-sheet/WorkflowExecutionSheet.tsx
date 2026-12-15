import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import {Skeleton} from '@/components/ui/skeleton';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {WorkflowIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';

import WorkflowExecutionDetail from './WorkflowExecutionDetail';
import useWorkflowExecutionSheet from './hooks/useWorkflowExecutionSheet';

const WorkflowExecutionSheet = () => {
    const {
        copilotEnabled,
        copilotPanelOpen,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        workflowExecution,
        workflowExecutionId,
        workflowExecutionLoading,
        workflowExecutionSheetOpen,
    } = useWorkflowExecutionSheet();

    const integrationVersion = workflowExecution?.integrationInstanceConfiguration?.integrationVersion;

    return (
        <Sheet onOpenChange={handleOpenChange} open={workflowExecutionSheetOpen}>
            <VisuallyHidden.Root>
                <SheetTitle>{`${workflowExecution?.integration?.name ?? ''} / ${workflowExecution?.workflow?.label ?? ''}`}</SheetTitle>
            </VisuallyHidden.Root>

            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto w-[90%] flex-row gap-0 rounded-md bg-surface-neutral-secondary p-0 sm:max-w-[90%]"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <div className="flex min-w-0 flex-1 flex-col">
                    <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                        <div className="flex items-center gap-x-2">
                            <WorkflowIcon />

                            {workflowExecutionLoading ? (
                                <Skeleton className="h-6 w-48" />
                            ) : (
                                <span className="flex gap-x-1 text-base text-content-neutral-secondary">
                                    {`${workflowExecution?.integration?.name ?? ''} /`}

                                    <strong className="text-content-neutral-primary">
                                        {workflowExecution?.workflow?.label}
                                    </strong>

                                    {integrationVersion != null && <span>{`/ V${integrationVersion}`}</span>}
                                </span>
                            )}
                        </div>

                        <div className="flex items-center gap-1">
                            {copilotEnabled && (
                                <CopilotIconButton
                                    ariaLabel="Open Copilot panel"
                                    disabled={workflowExecutionLoading || !workflowExecution || copilotPanelOpen}
                                    onClick={handleCopilotClick}
                                />
                            )}

                            <SheetCloseButton />
                        </div>
                    </header>

                    <WorkflowExecutionDetail
                        enabled={workflowExecutionSheetOpen}
                        workflowExecutionId={workflowExecutionId}
                    />
                </div>

                <CopilotPanel
                    className="h-full rounded-r-md border-l border-l-border/50"
                    onClose={handleCopilotClose}
                    open={copilotPanelOpen}
                />
            </SheetContent>
        </Sheet>
    );
};

export default WorkflowExecutionSheet;
