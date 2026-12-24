import Button from '@/components/Button/Button';
import {Dialog, DialogBody, DialogContent, DialogHeader, DialogMain, DialogTrigger} from '@/components/Dialog';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {ScrollArea, ScrollBar} from '@/components/ui/scroll-area';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import WorkflowExecutionContent from '@/shared/components/workflow-executions/WorkflowExecutionContent';
import WorkflowExecutionContentClipboardButton from '@/shared/components/workflow-executions/WorkflowExecutionContentClipboardButton';
import WorkflowExecutionLogsContent from '@/shared/components/workflow-executions/WorkflowExecutionLogsContent';
import {getDisplayValue, hasDialogContentValue} from '@/shared/components/workflow-executions/WorkflowExecutionsUtils';
import useClusterElementCallValues from '@/shared/components/workflow-executions/hooks/useClusterElementCallValues';
import {isSameExecution} from '@/shared/components/workflow-executions/util/executionSelectionKey';
import {
    ClusterElementCallTaskExecutionI,
    isClusterElementCallTaskExecution,
} from '@/shared/components/workflow-executions/util/toClusterElementCallTaskExecutions';
import {EXECUTIONS_PANEL_HEADER_CLASS_NAME} from '@/shared/components/workflow-executions/workflowExecutionsPanelClassNames';
import {Job, TaskExecution, TriggerExecution} from '@/shared/middleware/automation/workflow/execution';
import {TabValueType} from '@/shared/types';
import {AlertCircleIcon, ExpandIcon, ListIcon, ScrollTextIcon, SquarePenIcon} from 'lucide-react';
import {ReactNode, useCallback, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface WorkflowExecutionsTabsPanelProps {
    activeTab: TabValueType;
    detailsHidden?: boolean;
    dialogOpen?: boolean;
    isEditorEnvironment?: boolean;
    job?: Job;
    onEditSubflowClick?: (workflowUuid: string) => void;
    onSeeExecutionsClick?: (job: Job) => void;
    selectedItem: TriggerExecution | TaskExecution | undefined;
    selectedItemDataLoading?: boolean;
    selectedItemInput?: TaskExecution['input'];
    selectedItemOutput?: TaskExecution['output'];
    setActiveTab: (value: TabValueType) => void;
    setDialogOpen?: (open: boolean) => void;
    triggerExecution?: TriggerExecution;
}

const WorkflowExecutionDetailsHiddenMessage = () => (
    <div className="flex items-center justify-center p-4">
        <span className="text-sm text-muted-foreground">
            You do not have permission to see the inputs, outputs and logs of this run.
        </span>
    </div>
);

interface ExecutionDataTabContentProps {
    children: ReactNode;
    detailsHidden?: boolean;
    emptyMessage: string;
    hasData: boolean;
    loading?: boolean;
}

const ExecutionDataTabContent = ({
    children,
    detailsHidden,
    emptyMessage,
    hasData,
    loading,
}: ExecutionDataTabContentProps) => {
    if (detailsHidden) {
        return <WorkflowExecutionDetailsHiddenMessage />;
    }

    if (loading || !hasData) {
        return (
            <div className="flex items-center">
                <span className="text-sm text-muted-foreground">{loading ? 'Loading…' : emptyMessage}</span>
            </div>
        );
    }

    return children;
};

const WorkflowExecutionsTabsPanel = ({
    activeTab,
    detailsHidden = false,
    dialogOpen = false,
    isEditorEnvironment = false,
    job,
    onEditSubflowClick,
    onSeeExecutionsClick,
    selectedItem,
    selectedItemDataLoading,
    selectedItemInput,
    selectedItemOutput,
    setActiveTab,
    setDialogOpen,
    triggerExecution,
}: WorkflowExecutionsTabsPanelProps) => {
    const [logsToolbarContainer, setLogsToolbarContainer] = useState<HTMLDivElement | null>(null);

    const callExecution =
        selectedItem && isClusterElementCallTaskExecution(selectedItem as TaskExecution)
            ? (selectedItem as ClusterElementCallTaskExecutionI)
            : undefined;

    const callValues = useClusterElementCallValues({
        callExecution,
        isEditorEnvironment,
        jobId: detailsHidden ? undefined : job?.id,
    });

    const displayedItem = useMemo(
        () =>
            callExecution
                ? ({...callExecution, input: callValues.input, output: callValues.output} as TaskExecution)
                : selectedItem,
        [callExecution, callValues.input, callValues.output, selectedItem]
    );

    const resolvedInput = selectedItemInput !== undefined ? selectedItemInput : displayedItem?.input;
    const resolvedOutput = selectedItemOutput !== undefined ? selectedItemOutput : displayedItem?.output;
    const resolvedDataLoading = selectedItemDataLoading || callValues.isLoading;

    const resolvedItem = useMemo(
        () =>
            displayedItem
                ? ({...displayedItem, input: resolvedInput, output: resolvedOutput} as TaskExecution)
                : undefined,
        [displayedItem, resolvedInput, resolvedOutput]
    );

    const handleValueChange = useCallback((value: string) => setActiveTab(value as TabValueType), [setActiveTab]);

    const displayValue = useMemo(
        () =>
            getDisplayValue({
                job,
                selectedItem: resolvedItem,
                tab: activeTab,
                triggerExecution,
            }),
        [job, resolvedItem, activeTab, triggerExecution]
    );

    const hasDialogContent = useMemo(
        () =>
            hasDialogContentValue({
                job,
                selectedItem: resolvedItem,
                tab: activeTab,
                triggerExecution,
            }),
        [job, resolvedItem, activeTab, triggerExecution]
    );

    const hasOutcome = callExecution?.clusterElementCallOutcome !== undefined;

    const isTriggerExecution = isSameExecution(selectedItem, triggerExecution);

    const itemLabel = isTriggerExecution
        ? triggerExecution?.workflowTrigger?.label
        : selectedItem && 'workflowTask' in selectedItem
          ? (selectedItem as TaskExecution).workflowTask?.label
          : undefined;

    const workflowNodeName = isTriggerExecution
        ? triggerExecution?.workflowTrigger?.name
        : selectedItem && 'workflowTask' in selectedItem
          ? (selectedItem as TaskExecution).workflowTask?.name
          : undefined;

    const subflowTaskExecution =
        !isTriggerExecution && selectedItem && 'workflowTask' in selectedItem
            ? (selectedItem as TaskExecution)
            : undefined;

    const subflowWorkflowUuid = subflowTaskExecution?.workflowTask?.parameters?.workflowUuid as string | undefined;

    const childJob = subflowTaskExecution?.childJob;

    const handleSeeExecutionsClick = useCallback(() => {
        onSeeExecutionsClick?.(childJob!);
    }, [onSeeExecutionsClick, childJob]);

    const handleEditSubflowClick = useCallback(() => {
        onEditSubflowClick?.(subflowWorkflowUuid!);
    }, [onEditSubflowClick, subflowWorkflowUuid]);

    return (
        <Tabs
            className="flex h-full flex-col gap-0"
            defaultValue={activeTab}
            onValueChange={handleValueChange}
            value={activeTab}
        >
            <div className={twMerge(EXECUTIONS_PANEL_HEADER_CLASS_NAME, 'justify-between')}>
                <div className="flex items-center gap-2">
                    <div>{selectedItem?.icon && <LazyLoadSVG className="size-5" src={selectedItem?.icon || ''} />}</div>

                    <span className="text-sm font-semibold">{itemLabel || selectedItem?.title}</span>

                    <span className="text-xs text-muted-foreground">{`(${workflowNodeName})`}</span>

                    {childJob && onSeeExecutionsClick && (
                        <Button
                            className="ml-2"
                            label="See Executions"
                            onClick={handleSeeExecutionsClick}
                            size="xxs"
                            variant="default"
                        />
                    )}

                    {subflowWorkflowUuid && onEditSubflowClick && (
                        <Button
                            icon={<SquarePenIcon />}
                            label="Edit"
                            onClick={handleEditSubflowClick}
                            size="xxs"
                            variant="outline"
                        />
                    )}
                </div>

                <div className="flex items-center gap-2 pr-2 text-xs text-muted-foreground">
                    <span>
                        {activeTab === 'input'
                            ? selectedItem?.startDate &&
                              (selectedItem.startDate instanceof Date
                                  ? selectedItem.startDate.toLocaleDateString()
                                  : new Date(selectedItem.startDate).toLocaleDateString())
                            : selectedItem?.endDate &&
                              (selectedItem.endDate instanceof Date
                                  ? selectedItem.endDate.toLocaleDateString()
                                  : new Date(selectedItem.endDate).toLocaleDateString())}
                    </span>

                    <span>
                        {activeTab === 'input'
                            ? selectedItem?.startDate &&
                              (selectedItem.startDate instanceof Date
                                  ? selectedItem.startDate.toLocaleTimeString()
                                  : new Date(selectedItem.startDate).toLocaleTimeString())
                            : selectedItem?.endDate &&
                              (selectedItem.endDate instanceof Date
                                  ? selectedItem.endDate.toLocaleTimeString()
                                  : new Date(selectedItem.endDate).toLocaleTimeString())}
                    </span>
                </div>
            </div>

            <div className="flex items-center justify-between px-3">
                <TabsList>
                    {hasOutcome ? (
                        <TabsTrigger className="flex items-center gap-x-1" value="details">
                            <ListIcon className="size-4" />

                            <span>Details</span>
                        </TabsTrigger>
                    ) : (
                        <>
                            <TabsTrigger value="input">Input</TabsTrigger>

                            <TabsTrigger value="output">Output</TabsTrigger>
                        </>
                    )}

                    {selectedItem?.error && (
                        <TabsTrigger className="flex items-center gap-x-1" value="error">
                            <AlertCircleIcon className="size-4 text-content-destructive-primary" />

                            <span className="text-content-destructive-primary">Error</span>
                        </TabsTrigger>
                    )}

                    <TabsTrigger className="flex items-center gap-x-1" value="logs">
                        <ScrollTextIcon className="size-4" />

                        <span>Logs</span>
                    </TabsTrigger>
                </TabsList>

                {activeTab === 'logs' && <div className="ml-6 min-w-0 flex-1" ref={setLogsToolbarContainer} />}

                {hasDialogContent && !detailsHidden && (
                    <div className="flex items-center gap-x-2 pr-1">
                        {setDialogOpen && (
                            <Dialog onOpenChange={setDialogOpen} open={dialogOpen}>
                                <DialogTrigger asChild>
                                    <Button icon={<ExpandIcon />} size="iconXs" variant="ghost" />
                                </DialogTrigger>

                                <DialogContent size="xl">
                                    <DialogMain>
                                        <DialogHeader
                                            endContent={
                                                <WorkflowExecutionContentClipboardButton value={displayValue} />
                                            }
                                            title={activeTab.toUpperCase()}
                                        />

                                        <DialogBody>
                                            <WorkflowExecutionContent
                                                error={activeTab === 'error' ? selectedItem?.error : undefined}
                                                input={activeTab === 'input' ? resolvedInput : undefined}
                                                jobInputs={
                                                    activeTab === 'output' && isTriggerExecution
                                                        ? job?.inputs
                                                        : undefined
                                                }
                                                output={
                                                    activeTab === 'output' && !isTriggerExecution
                                                        ? resolvedOutput
                                                        : undefined
                                                }
                                                workflowTriggerName={
                                                    activeTab === 'output' && isTriggerExecution
                                                        ? triggerExecution?.workflowTrigger?.name
                                                        : undefined
                                                }
                                            />
                                        </DialogBody>
                                    </DialogMain>
                                </DialogContent>
                            </Dialog>
                        )}

                        <WorkflowExecutionContentClipboardButton value={displayValue} />
                    </div>
                )}
            </div>

            <ScrollArea className="min-h-0 flex-1">
                <div className="mb-4">
                    <TabsContent className="p-3" value="input">
                        <ExecutionDataTabContent
                            detailsHidden={detailsHidden}
                            emptyMessage="No input data"
                            hasData={!!resolvedInput}
                            loading={resolvedDataLoading}
                        >
                            <WorkflowExecutionContent input={resolvedInput} />
                        </ExecutionDataTabContent>
                    </TabsContent>

                    <TabsContent className="p-3" value="output">
                        <ExecutionDataTabContent
                            detailsHidden={detailsHidden}
                            emptyMessage="No output data"
                            hasData={resolvedOutput !== undefined}
                            loading={resolvedDataLoading}
                        >
                            <WorkflowExecutionContent
                                jobInputs={isTriggerExecution ? job?.inputs : undefined}
                                output={isTriggerExecution ? undefined : resolvedOutput}
                                workflowTriggerName={
                                    isTriggerExecution ? triggerExecution?.workflowTrigger?.name : undefined
                                }
                            />
                        </ExecutionDataTabContent>
                    </TabsContent>

                    <TabsContent className="p-3" value="details">
                        <WorkflowExecutionContent output={callExecution?.output} />
                    </TabsContent>

                    <TabsContent className="p-3" value="error">
                        <WorkflowExecutionContent error={selectedItem?.error} />
                    </TabsContent>

                    <TabsContent className="h-full p-3" value="logs">
                        {detailsHidden ? (
                            <WorkflowExecutionDetailsHiddenMessage />
                        ) : (
                            (job?.id || triggerExecution?.id) && (
                                <WorkflowExecutionLogsContent
                                    clusterElementCallId={callExecution?.clusterElementCallId}
                                    isEditorEnvironment={isEditorEnvironment}
                                    jobId={job?.id}
                                    taskExecutionId={
                                        callExecution
                                            ? callExecution.parentTaskExecutionId
                                            : selectedItem && 'workflowTask' in selectedItem
                                              ? selectedItem.id
                                              : undefined
                                    }
                                    toolbarContainer={logsToolbarContainer}
                                    triggerExecutionId={isTriggerExecution ? triggerExecution?.id : undefined}
                                />
                            )
                        )}
                    </TabsContent>
                </div>

                <ScrollBar orientation="horizontal" />

                <ScrollBar orientation="vertical" />
            </ScrollArea>
        </Tabs>
    );
};

export default WorkflowExecutionsTabsPanel;
