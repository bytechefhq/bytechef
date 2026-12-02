import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import {Skeleton} from '@/components/ui/skeleton';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {SparklesIcon, WorkflowIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';

import {getProjectVersion} from '../../utils/workflowExecutionsTable';
import WorkflowExecutionDetail from './WorkflowExecutionDetail';
import useWorkflowExecutionSheet from './hooks/useWorkflowExecutionSheet';

interface WorkflowExecutionSheetProps {
    embedded?: boolean;
}

const WorkflowExecutionSheet = ({embedded = false}: WorkflowExecutionSheetProps) => {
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

    const projectVersion = workflowExecution ? getProjectVersion(workflowExecution) : undefined;

    return (
        <Sheet onOpenChange={handleOpenChange} open={workflowExecutionSheetOpen}>
            <VisuallyHidden.Root>
                <SheetTitle>{`${workflowExecution?.project?.name}/${workflowExecution?.workflow?.label}`}</SheetTitle>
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
                                    {`${workflowExecution?.project?.name} /`}

                                    <strong className="text-content-neutral-primary">
                                        {workflowExecution?.workflow?.label}
                                    </strong>

                                    {projectVersion != null && <span>{`/ V${projectVersion}`}</span>}
                                </span>
                            )}
                        </div>

                        <div className="flex items-center gap-1">
                            {copilotEnabled && (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <Button
                                            className="relative [&_svg]:size-5"
                                            disabled={workflowExecutionLoading}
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

                            <SheetCloseButton />
                        </div>
                    </header>

                    <WorkflowExecutionDetail
                        embedded={embedded}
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
