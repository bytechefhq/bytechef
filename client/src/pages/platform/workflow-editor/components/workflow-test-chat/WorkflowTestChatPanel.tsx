import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Thread} from '@/components/assistant-ui/thread';
import {
    WorkflowTestChatRuntimeProvider,
    WorkflowTestChatRuntimeProviderHandleI,
} from '@/pages/platform/workflow-editor/components/workflow-test-chat/runtime-providers/WorkflowTestChatRuntimeProvider';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {CANVAS_KEYS_BLOCKED_ATTRIBUTE} from '@/shared/util/keyboardFocusGuards';
import {MessageSquareXIcon, XIcon} from 'lucide-react';
import {useEffect, useRef} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const WorkflowTestChatPanel = () => {
    const runtimeProviderRef = useRef<WorkflowTestChatRuntimeProviderHandleI>(null);

    const {generateConversationId, resetMessages, setWorkflowTestChatPanelOpen, workflowTestChatPanelOpen} =
        useWorkflowTestChatStore(
            useShallow((state) => ({
                generateConversationId: state.generateConversationId,
                resetMessages: state.resetMessages,
                setWorkflowTestChatPanelOpen: state.setWorkflowTestChatPanelOpen,
                workflowTestChatPanelOpen: state.workflowTestChatPanelOpen,
            }))
        );

    const copilotLayoutShifted = useCopilotLayoutShifted();

    const handlePanelClose = () => {
        setWorkflowTestChatPanelOpen(false);
    };

    const handleResetChatClick = () => {
        runtimeProviderRef.current?.reset();

        resetMessages();

        generateConversationId();
    };

    useEffect(() => {
        generateConversationId();
    }, [generateConversationId, workflowTestChatPanelOpen]);

    if (!workflowTestChatPanelOpen) {
        return <></>;
    }

    return (
        <div
            className={twMerge(
                'absolute inset-y-4 top-[15px] bottom-6 z-10 w-screen max-w-workflow-node-details-panel-width overflow-hidden rounded-lg border border-stroke-neutral-secondary bg-background',
                copilotLayoutShifted ? 'right-[57px]' : 'right-[69px]'
            )}
            {...{[CANVAS_KEYS_BLOCKED_ATTRIBUTE]: ''}}
        >
            <div className="flex h-full flex-col divide-y divide-stroke-neutral-secondary bg-surface-main">
                <header className="flex items-center p-4 text-lg font-medium">
                    <span>Playground</span>

                    <div className="ml-auto flex items-center gap-2">
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Reset the conversation"
                                    icon={<MessageSquareXIcon />}
                                    onClick={handleResetChatClick}
                                    size="iconSm"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Reset conversation</TooltipContent>
                        </Tooltip>

                        <Button
                            aria-label="Close the playground panel"
                            icon={<XIcon />}
                            onClick={handlePanelClose}
                            size="iconSm"
                            variant="ghost"
                        />
                    </div>
                </header>

                <div className="absolute inset-x-0 top-16 bottom-0">
                    <WorkflowTestChatRuntimeProvider ref={runtimeProviderRef}>
                        <Thread dataComponents={aiChatDataComponents} />
                    </WorkflowTestChatRuntimeProvider>
                </div>
            </div>
        </div>
    );
};

export default WorkflowTestChatPanel;
