import Button from '@/components/Button/Button';
import {Dialog, DialogClose, DialogContent, DialogTitle} from '@/components/Dialog';
import AiAgentEditor from '@/pages/platform/cluster-element-editor/ai-agent-editor/AiAgentEditor';
import AiAgentEvals from '@/pages/platform/cluster-element-editor/ai-agent-evals/AiAgentEvals';
import useAiAgentEvals from '@/pages/platform/cluster-element-editor/ai-agent-evals/hooks/useAiAgentEvals';
import useAiAgentEvalsCopilot from '@/pages/platform/cluster-element-editor/ai-agent-evals/hooks/useAiAgentEvalsCopilot';
import {useAiAgentEvalsStore} from '@/pages/platform/cluster-element-editor/ai-agent-evals/stores/useAiAgentEvalsStore';
import ClusterElementsWorkflowEditor from '@/pages/platform/cluster-element-editor/components/ClusterElementsWorkflowEditor';
import ClusterElementsWorkflowEditorHeader from '@/pages/platform/cluster-element-editor/components/ClusterElementsWorkflowEditorHeader';
import DataStreamEditor from '@/pages/platform/cluster-element-editor/data-stream-editor/DataStreamEditor';
import {DataPillPanelSkeleton} from '@/pages/platform/workflow-editor/components/WorkflowEditorSkeletons';
import WorkflowNodeDetailsPanel from '@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel';
import useClusterElementsCanvasDialog from '@/pages/platform/workflow-editor/components/hooks/useClusterElementsCanvasDialog';
import {useClusterElementsCanvasDialogStore} from '@/pages/platform/workflow-editor/components/stores/useClusterElementsCanvasDialogStore';
import useDataPillPanelStore from '@/pages/platform/workflow-editor/stores/useDataPillPanelStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import CopilotPanel from '@/shared/components/copilot/CopilotPanel';
import {ComponentDefinitionBasic, WorkflowNodeOutput} from '@/shared/middleware/platform/configuration';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {XIcon} from 'lucide-react';
import {VisuallyHidden} from 'radix-ui';
import {CSSProperties, Suspense, lazy, useEffect, useState} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const AiAgentTestingPanel = lazy(
    () =>
        import('@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-testing-panel/AiAgentTestingPanel')
);
const DataPillPanel = lazy(() => import('./datapills/DataPillPanel'));

function getToggleEditorLabel(isAiAgentClusterRoot: boolean, isSpringAgentClusterRoot: boolean): string {
    if (isSpringAgentClusterRoot) {
        return 'Switch to Spring Agent editor';
    }

    return isAiAgentClusterRoot ? 'Switch to AI Agent editor' : 'Switch to DataStream editor';
}

interface ClusterElementsCanvasDialogProps {
    onOpenChange: (open: boolean) => void;
    open: boolean;
    previousComponentDefinitions: ComponentDefinitionBasic[];
    updateWorkflowMutation: UpdateWorkflowMutationType;
    workflowNodeOutputs: WorkflowNodeOutput[];
}

const ClusterElementsCanvasDialog = ({
    onOpenChange,
    open,
    previousComponentDefinitions,
    updateWorkflowMutation,
    workflowNodeOutputs,
}: ClusterElementsCanvasDialogProps) => {
    const [shouldRenderDataPillPanel, setShouldRenderDataPillPanel] = useState(false);
    const [isDataPillPanelVisible, setIsDataPillPanelVisible] = useState(false);

    const {evalsPanelOpen, setEvalsPanelOpen} = useAiAgentEvalsStore();
    const {copilotPanelOpen, showAiAgentEditor, showDataStreamEditor, testingPanelOpen} =
        useClusterElementsCanvasDialogStore(
            useShallow((state) => ({
                copilotPanelOpen: state.copilotPanelOpen,
                showAiAgentEditor: state.showAiAgentEditor,
                showDataStreamEditor: state.showDataStreamEditor,
                testingPanelOpen: state.testingPanelOpen,
            }))
        );
    const dataPillPanelOpen = useDataPillPanelStore((state) => state.dataPillPanelOpen);
    const workflowNodeDetailsPanelOpen = useWorkflowNodeDetailsPanelStore(
        (state) => state.workflowNodeDetailsPanelOpen
    );
    const ff_4553 = useFeatureFlagsStore()('ff-4553');

    const {handleClose: handleEvalsClose} = useAiAgentEvals();
    const {
        copilotEnabled,
        handleClose,
        handleCloseTestingPanel,
        handleCopilotClick,
        handleCopilotClose,
        handleOpenChange,
        handlePointerDownOutside,
        handleTestClick,
        handleToggleEditor,
        isAiAgentClusterRoot,
        isDataStreamClusterRoot,
        isDataStreamSimpleModeAvailable,
        isSpringAgentClusterRoot,
        isTestableAgentClusterRoot,
    } = useClusterElementsCanvasDialog({
        onOpenChange,
    });

    useAiAgentEvalsCopilot();

    useEffect(() => {
        let outerRafId: number | undefined;
        let innerRafId: number | undefined;
        let timerId: ReturnType<typeof setTimeout> | undefined;

        if (dataPillPanelOpen) {
            setShouldRenderDataPillPanel(true);

            outerRafId = requestAnimationFrame(() => {
                innerRafId = requestAnimationFrame(() => {
                    setIsDataPillPanelVisible(true);
                });
            });
        } else {
            setIsDataPillPanelVisible(false);

            timerId = setTimeout(() => setShouldRenderDataPillPanel(false), 300);
        }

        return () => {
            if (outerRafId !== undefined) {
                cancelAnimationFrame(outerRafId);
            }

            if (innerRafId !== undefined) {
                cancelAnimationFrame(innerRafId);
            }

            if (timerId !== undefined) {
                clearTimeout(timerId);
            }
        };
    }, [dataPillPanelOpen]);

    return (
        <Dialog onOpenChange={handleOpenChange} open={open}>
            <DialogContent
                className="absolute top-12 bottom-4 left-16 flex h-[calc(100vh-64px)] w-[calc(100vw-80px)] max-w-none translate-x-0 translate-y-0 flex-col gap-2 overflow-hidden border bg-surface-main p-0 duration-300 data-[state=closed]:slide-out-to-left-0 data-[state=closed]:slide-out-to-top-0 data-[state=open]:slide-in-from-left-0 data-[state=open]:slide-in-from-top-0 sm:max-w-none"
                onPointerDownOutside={handlePointerDownOutside}
                size="custom"
                style={{'--tw-enter-scale': '1', '--tw-exit-scale': '1'} as CSSProperties}
            >
                <VisuallyHidden.Root>
                    <DialogTitle>Cluster elements canvas</DialogTitle>
                </VisuallyHidden.Root>

                {isDataStreamClusterRoot && showDataStreamEditor ? (
                    <div className="flex size-full min-h-0 overflow-hidden">
                        <DataStreamEditor
                            className={twMerge(
                                'transition-[margin] duration-300 ease-in-out',
                                copilotPanelOpen && 'mr-[450px]'
                            )}
                            copilotEnabled={copilotEnabled}
                            onClose={handleClose}
                            onCopilotClick={handleCopilotClick}
                            onToggleEditor={isDataStreamSimpleModeAvailable ? handleToggleEditor : undefined}
                        />

                        <CopilotPanel
                            className="absolute inset-y-0 right-0 rounded-r-md border-l border-l-border/50"
                            headerClassName="py-4"
                            onClose={handleCopilotClose}
                            open={copilotPanelOpen}
                        />
                    </div>
                ) : showAiAgentEditor ? (
                    <div className="flex size-full min-h-0 overflow-hidden">
                        <AiAgentEditor
                            className={twMerge(
                                'transition-[margin] duration-300 ease-in-out',
                                copilotPanelOpen && 'mr-[450px]'
                            )}
                            copilotEnabled={copilotEnabled}
                            onClose={handleClose}
                            onCopilotClick={handleCopilotClick}
                            onToggleEditor={handleToggleEditor}
                            previousComponentDefinitions={previousComponentDefinitions}
                            workflowNodeOutputs={workflowNodeOutputs}
                        />

                        <CopilotPanel
                            className="absolute inset-y-0 right-0 rounded-r-md border-l border-l-border/50"
                            headerClassName="py-4"
                            onClose={handleCopilotClose}
                            open={copilotPanelOpen}
                        />
                    </div>
                ) : (
                    <>
                        <div
                            className={twMerge(
                                'relative min-h-0 flex-1 rounded-lg bg-surface-popover-canvas transition-[margin] duration-300 ease-in-out',
                                copilotPanelOpen && !workflowNodeDetailsPanelOpen && 'mr-[450px]',
                                workflowNodeDetailsPanelOpen && !copilotPanelOpen && 'mr-[465px]',
                                workflowNodeDetailsPanelOpen && copilotPanelOpen && 'mr-[915px]'
                            )}
                        >
                            <div className="absolute inset-0">
                                <ClusterElementsWorkflowEditor />
                            </div>

                            <ClusterElementsWorkflowEditorHeader
                                copilotEnabled={copilotEnabled}
                                onCopilotClick={handleCopilotClick}
                                onEvalsClick={
                                    ff_4553 && isTestableAgentClusterRoot ? () => setEvalsPanelOpen(true) : undefined
                                }
                                onTestClick={handleTestClick}
                                onToggleEditor={handleToggleEditor}
                                showSkills={isAiAgentClusterRoot}
                                showTestButton={isTestableAgentClusterRoot}
                                showToggleEditor={
                                    isAiAgentClusterRoot ||
                                    isSpringAgentClusterRoot ||
                                    (isDataStreamClusterRoot && isDataStreamSimpleModeAvailable)
                                }
                                toggleEditorLabel={getToggleEditorLabel(isAiAgentClusterRoot, isSpringAgentClusterRoot)}
                            />
                        </div>

                        <WorkflowNodeDetailsPanel
                            className={twMerge(
                                'absolute inset-y-0 right-0 rounded-l-none transition-[right] duration-300 ease-in-out',
                                copilotPanelOpen && 'right-[450px] rounded-r-none border-r-0'
                            )}
                            closeButton={
                                <DialogClose asChild>
                                    <Button icon={<XIcon />} size="icon" title="Close the canvas" variant="ghost" />
                                </DialogClose>
                            }
                            previousComponentDefinitions={previousComponentDefinitions}
                            updateWorkflowMutation={updateWorkflowMutation}
                            workflowNodeOutputs={workflowNodeOutputs}
                        />

                        {shouldRenderDataPillPanel && (
                            <Suspense
                                fallback={
                                    <DataPillPanelSkeleton
                                        className={twMerge(
                                            'absolute inset-y-0 right-[465px] rounded-none transition-[right,transform,opacity] duration-300 ease-in-out',
                                            copilotPanelOpen && 'right-[915px]',
                                            !isDataPillPanelVisible && 'translate-x-8 opacity-0'
                                        )}
                                    />
                                }
                            >
                                <DataPillPanel
                                    className={twMerge(
                                        'absolute inset-y-0 right-[465px] rounded-none transition-[right,transform,opacity] duration-300 ease-in-out',
                                        copilotPanelOpen && 'right-[915px]',
                                        !isDataPillPanelVisible && 'translate-x-8 opacity-0'
                                    )}
                                    previousComponentDefinitions={previousComponentDefinitions}
                                    workflowNodeOutputs={workflowNodeOutputs}
                                />
                            </Suspense>
                        )}

                        {testingPanelOpen && (
                            <div
                                className={twMerge(
                                    'absolute inset-y-0 right-0 z-10 w-[800px] overflow-hidden border-r border-l bg-background transition-[right] duration-300 ease-in-out',
                                    workflowNodeDetailsPanelOpen && !copilotPanelOpen && 'right-[465px]',
                                    copilotPanelOpen && !workflowNodeDetailsPanelOpen && 'right-[450px]',
                                    copilotPanelOpen && workflowNodeDetailsPanelOpen && 'right-[915px]'
                                )}
                            >
                                <Suspense fallback={null}>
                                    <AiAgentTestingPanel
                                        contentClassName="rounded-none"
                                        headerClassName="px-4 pt-4"
                                        onClose={handleCloseTestingPanel}
                                    />
                                </Suspense>
                            </div>
                        )}

                        {evalsPanelOpen && (
                            <div
                                className={twMerge(
                                    'absolute inset-y-0 right-0 left-0 z-20 flex flex-col overflow-y-auto rounded-lg bg-surface-neutral-primary transition-[right] duration-300 ease-in-out',
                                    copilotPanelOpen && 'right-[450px]'
                                )}
                            >
                                <div className="flex items-center justify-between border-b border-b-border/50 p-4">
                                    <div className="text-lg font-semibold">Evals</div>

                                    <div className="flex items-center gap-1">
                                        {copilotEnabled && (
                                            <CopilotIconButton
                                                ariaLabel="Open evals Copilot"
                                                onClick={handleCopilotClick}
                                            />
                                        )}

                                        <Button
                                            icon={<XIcon />}
                                            onClick={handleEvalsClose}
                                            size="icon"
                                            title="Close evals"
                                            variant="ghost"
                                        />
                                    </div>
                                </div>

                                <div className="flex min-h-0 flex-1 flex-col overflow-y-auto">
                                    <AiAgentEvals />
                                </div>
                            </div>
                        )}

                        <CopilotPanel
                            className="absolute inset-y-0 right-0 rounded-r-md border-l"
                            headerClassName="py-6"
                            onClose={handleCopilotClose}
                            open={copilotPanelOpen}
                        />
                    </>
                )}
            </DialogContent>
        </Dialog>
    );
};

export default ClusterElementsCanvasDialog;
