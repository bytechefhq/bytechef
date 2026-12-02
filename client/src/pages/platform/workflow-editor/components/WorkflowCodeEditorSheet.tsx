import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import UnsavedChangesAlertDialog from '@/components/UnsavedChangesAlertDialog';
import {ButtonGroup, ButtonGroupSeparator} from '@/components/ui/button-group';
import {ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import {ScrollArea} from '@/components/ui/scroll-area';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import RunDisabledReasons from '@/pages/platform/workflow-editor/components/RunDisabledReasons';
import WorkflowExecutionsTestOutput from '@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput';
import {useEvaluatorFunctionDefinitions} from '@/pages/platform/workflow-editor/components/properties/components/property-mentions-input/useEvaluatorFunctionDefinitions';
import WorkflowTestConfigurationDialog from '@/pages/platform/workflow-editor/components/workflow-test-configuration/WorkflowTestConfigurationDialog';
import useWorkflowCodeEditorSheet from '@/pages/platform/workflow-editor/hooks/useWorkflowCodeEditorSheet';
import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import CopilotBetaTag from '@/shared/components/copilot/CopilotBetaTag';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {CompletionContextType} from '@/shared/components/monaco/completion/completionTypes';
import {useCompletionContext} from '@/shared/components/monaco/completion/useCompletionContext';
import {useComponentCatalog} from '@/shared/components/monaco/completion/useComponentCatalog';
import {useOperationPropertyLoaders} from '@/shared/components/monaco/completion/useOperationPropertyLoaders';
import {useWorkflowNodeOutputsForCompletion} from '@/shared/components/monaco/completion/useWorkflowNodeOutputsForCompletion';
import {PlatformType} from '@/shared/middleware/graphql';
import {Workflow, WorkflowTestConfiguration} from '@/shared/middleware/platform/configuration';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {
    AlertTriangleIcon,
    ChevronDownIcon,
    CodeXmlIcon,
    InfoIcon,
    PlayIcon,
    RefreshCwIcon,
    SaveIcon,
    Settings2Icon,
    SparklesIcon,
    SquareIcon,
} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';
import {Suspense, lazy, useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import type {editor} from 'monaco-editor';

interface WorkflowCodeEditorSheetProps {
    invalidateWorkflowQueries: () => void;
    onEditSubflowClick?: (workflowUuid: string) => void;
    onSheetOpenClose: (open: boolean) => void;
    runDisabled: boolean;
    sheetOpen: boolean;
    testConfigurationDisabled: boolean;
    workflow: Workflow;
    workflowTestConfiguration?: WorkflowTestConfiguration;
}

const MonacoEditor = lazy(() => import('@/shared/components/MonacoEditorWrapper'));

const WorkflowCodeEditorSheet = ({
    invalidateWorkflowQueries,
    onEditSubflowClick,
    onSheetOpenClose,
    runDisabled,
    sheetOpen,
    testConfigurationDisabled,
    workflow,
    workflowTestConfiguration,
}: WorkflowCodeEditorSheetProps) => {
    const [model, setModel] = useState<editor.ITextModel>();

    const {
        copilotEnabled,
        copilotPanelOpen,
        definition,
        dirty,
        errors,
        errorsAccordionOpen,
        handleCopilotClick,
        handleCopilotClose,
        handleDefinitionChange,
        handleOpenChange,
        handleRunClick,
        handleSaveClick,
        handleStopClick,
        handleUnsavedChangesAlertDialogClose,
        handleUnsavedChangesAlertDialogOpen,
        handleValidate,
        handleWorkflowTestConfigurationDialog,
        hasErrors,
        projectName,
        setErrorsAccordionOpen,
        setWarningsAccordionOpen,
        showWorkflowTestConfigurationDialog,
        unsavedChangesAlertDialogOpen,
        warnings,
        warningsAccordionOpen,
        workflowIsRunning,
        workflowTestExecution,
    } = useWorkflowCodeEditorSheet({invalidateWorkflowQueries, onSheetOpenClose, workflow});

    const showBottomPanel = useWorkflowEditorStore((state) => state.showBottomPanel);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {includeComponents, platformType} = useWorkflowEditor();

    const components = useComponentCatalog({
        embedded: platformType === PlatformType.Embedded,
        include: includeComponents,
    });
    const functions = useEvaluatorFunctionDefinitions();
    const getNodeOutputs = useWorkflowNodeOutputsForCompletion(workflow.id, currentEnvironmentId);
    const operationPropertyLoaders = useOperationPropertyLoaders(workflow.id, currentEnvironmentId);

    const completionContext = useMemo<CompletionContextType>(
        () => ({
            components,
            format: workflow.format?.toLowerCase() === 'yaml' ? 'yaml' : 'json',
            functions,
            getNodeOutputs,
            kind: 'workflowDefinition',
            ...operationPropertyLoaders,
        }),
        [components, functions, getNodeOutputs, operationPropertyLoaders, workflow.format]
    );

    useCompletionContext(model, completionContext);

    const readOnly = useWorkflowEditorReadOnly();

    return (
        <Sheet onOpenChange={handleOpenChange} open={sheetOpen}>
            <VisuallyHidden.Root>
                <SheetTitle>Edit Workflow</SheetTitle>
            </VisuallyHidden.Root>

            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto w-fit max-w-[95vw] flex-row gap-0 rounded-lg border border-stroke-neutral-secondary bg-surface-neutral-secondary p-0 transition-[width] duration-300 ease-in-out sm:max-w-[90vw]"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <div className="flex w-[75vw] min-w-0 flex-col">
                    <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-stroke-neutral-primary bg-surface-neutral-primary p-3">
                        <div className="flex items-center gap-2">
                            <CodeXmlIcon />

                            <div className="flex items-center justify-center gap-1 text-sm font-semibold">
                                <span>Edit</span>

                                <span className="font-normal text-content-neutral-secondary">{projectName} /</span>

                                <span>{workflow.label}</span>
                            </div>
                        </div>

                        <div className="flex items-center gap-2">
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span tabIndex={0}>
                                        <Button
                                            disabled={readOnly || testConfigurationDisabled}
                                            icon={<Settings2Icon />}
                                            label="Test Configuration"
                                            onClick={() => handleWorkflowTestConfigurationDialog(true)}
                                            variant="secondary"
                                        />
                                    </span>
                                </TooltipTrigger>

                                <TooltipContent>
                                    {testConfigurationDisabled
                                        ? 'Add a connection or an input to enable test configuration.'
                                        : 'Set the workflow test configuration.'}
                                </TooltipContent>
                            </Tooltip>

                            <ButtonGroup>
                                {!readOnly && (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <div>
                                                <Button
                                                    aria-label="Save current workflow"
                                                    className="rounded-r-none"
                                                    disabled={!dirty || hasErrors}
                                                    icon={<SaveIcon />}
                                                    onClick={() => handleSaveClick(workflow, definition)}
                                                    size="icon"
                                                    type="submit"
                                                />
                                            </div>
                                        </TooltipTrigger>

                                        <TooltipContent>
                                            {hasErrors
                                                ? 'Saving is disabled due to code errors.'
                                                : 'Save current workflow'}
                                        </TooltipContent>
                                    </Tooltip>
                                )}

                                {!readOnly && <ButtonGroupSeparator className="bg-stroke-brand-secondary" />}

                                {!readOnly && !workflowIsRunning && (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span tabIndex={0}>
                                                <Button
                                                    className="rounded-l-none"
                                                    disabled={runDisabled || dirty}
                                                    icon={<PlayIcon />}
                                                    label="Test"
                                                    onClick={handleRunClick}
                                                />
                                            </span>
                                        </TooltipTrigger>

                                        <TooltipContent>
                                            {runDisabled ? <RunDisabledReasons /> : 'Run the current workflow'}
                                        </TooltipContent>
                                    </Tooltip>
                                )}

                                {workflowIsRunning && (
                                    <Button
                                        icon={<SquareIcon />}
                                        label="Stop"
                                        onClick={handleStopClick}
                                        variant="destructive"
                                    />
                                )}
                            </ButtonGroup>

                            {copilotEnabled && (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <Button
                                            className="relative [&_svg]:size-5"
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

                    <div className="flex min-h-0 flex-1 flex-col gap-3 rounded-lg bg-surface-neutral-secondary p-3">
                        <ResizablePanelGroup className="min-h-0 flex-1 gap-3" orientation="vertical">
                            <ResizablePanel className="rounded-lg bg-surface-neutral-primary" defaultSize={750}>
                                <Suspense fallback={<MonacoEditorLoader />}>
                                    <MonacoEditor
                                        className="size-full py-3"
                                        defaultLanguage={workflow.format?.toLowerCase() ?? 'json'}
                                        onChange={(value) => handleDefinitionChange(value as string)}
                                        onMount={(mountedEditor) => {
                                            mountedEditor.focus();

                                            setModel(mountedEditor.getModel() ?? undefined);
                                        }}
                                        onValidate={handleValidate}
                                        options={{
                                            folding: true,
                                            foldingStrategy: 'indentation',
                                            ...(workflow.format?.toLowerCase() === 'yaml' && {
                                                quickSuggestions: {comments: 'off', other: 'on', strings: 'on'},
                                                wordBasedSuggestions: 'off',
                                            }),
                                            readOnly,
                                        }}
                                        value={definition}
                                    />
                                </Suspense>
                            </ResizablePanel>

                            {(workflowIsRunning || (workflowTestExecution && showBottomPanel)) && (
                                <ResizablePanel className="rounded-lg bg-surface-neutral-primary" defaultSize={500}>
                                    {workflowIsRunning && !workflowTestExecution?.job ? (
                                        <div className="flex size-full items-center justify-center gap-x-1 p-3 text-center">
                                            <span className="flex animate-spin text-content-neutral-tertiary">
                                                <RefreshCwIcon className="size-4" />
                                            </span>

                                            <span className="text-muted-foreground">Workflow is running...</span>
                                        </div>
                                    ) : (
                                        workflowTestExecution && (
                                            <WorkflowExecutionsTestOutput
                                                onEditSubflowClick={onEditSubflowClick}
                                                resizablePanelSize={400}
                                                workflowIsRunning={workflowIsRunning}
                                                workflowTestExecution={workflowTestExecution}
                                            />
                                        )
                                    )}
                                </ResizablePanel>
                            )}
                        </ResizablePanelGroup>

                        {errors?.length > 0 && (
                            <div className="flex w-full shrink-0 flex-col overflow-hidden rounded-lg border border-stroke-destructive-primary bg-surface-destructive-secondary">
                                <button
                                    aria-expanded={errorsAccordionOpen}
                                    className="flex w-full items-center gap-2 px-3 py-2 text-left"
                                    onClick={() => setErrorsAccordionOpen(!errorsAccordionOpen)}
                                    type="button"
                                >
                                    <InfoIcon className="text-content-destructive-primary" />

                                    <span className="text-sm font-semibold">Errors ({errors.length})</span>

                                    <span className="ml-auto flex items-center gap-1 text-xs font-medium underline">
                                        Show all
                                        <ChevronDownIcon
                                            className={twMerge('transition-all', errorsAccordionOpen && 'rotate-180')}
                                        />
                                    </span>
                                </button>

                                {errorsAccordionOpen && (
                                    <ScrollArea className="max-h-52">
                                        <ul className="flex flex-col gap-2 px-3 py-2">
                                            {errors.map((error, index) => (
                                                <li
                                                    className="gap-1.5 rounded-md bg-surface-neutral-primary px-3 py-1.5 text-sm dark:bg-surface-neutral-secondary"
                                                    key={`${error}_${index}`}
                                                >
                                                    {error}
                                                </li>
                                            ))}
                                        </ul>
                                    </ScrollArea>
                                )}
                            </div>
                        )}

                        {warnings?.length > 0 && (
                            <div className="flex w-full shrink-0 flex-col overflow-hidden rounded-lg border border-stroke-warning-secondary bg-surface-warning-secondary">
                                <button
                                    aria-expanded={warningsAccordionOpen}
                                    className="flex w-full items-center gap-2 px-3 py-2 text-left"
                                    onClick={() => setWarningsAccordionOpen(!warningsAccordionOpen)}
                                    type="button"
                                >
                                    <AlertTriangleIcon className="text-content-onwarning" />

                                    <span className="text-sm font-semibold">Warnings ({warnings.length})</span>

                                    <span className="ml-auto flex items-center gap-1 text-xs font-medium underline">
                                        Show all
                                        <ChevronDownIcon
                                            className={twMerge('transition-all', warningsAccordionOpen && 'rotate-180')}
                                        />
                                    </span>
                                </button>

                                {warningsAccordionOpen && (
                                    <ScrollArea className="max-h-52">
                                        <ul className="flex flex-col gap-2 px-3 py-2">
                                            {warnings.map((warning, index) => (
                                                <li
                                                    className="gap-1.5 rounded-md bg-surface-neutral-primary px-3 py-1.5 text-sm dark:bg-surface-neutral-secondary"
                                                    key={`${warning}_${index}`}
                                                >
                                                    {warning}
                                                </li>
                                            ))}
                                        </ul>
                                    </ScrollArea>
                                )}
                            </div>
                        )}
                    </div>
                </div>

                <CopilotPanel
                    className="h-full rounded-r-md border-l border-l-border/50"
                    onClose={handleCopilotClose}
                    open={copilotPanelOpen}
                />
            </SheetContent>

            <UnsavedChangesAlertDialog
                onCancel={() => handleUnsavedChangesAlertDialogOpen(false)}
                onClose={handleUnsavedChangesAlertDialogClose}
                open={unsavedChangesAlertDialogOpen}
            />

            {showWorkflowTestConfigurationDialog && (
                <WorkflowTestConfigurationDialog
                    onClose={() => handleWorkflowTestConfigurationDialog(false)}
                    workflow={workflow}
                    workflowTestConfiguration={workflowTestConfiguration}
                />
            )}
        </Sheet>
    );
};

export default WorkflowCodeEditorSheet;
