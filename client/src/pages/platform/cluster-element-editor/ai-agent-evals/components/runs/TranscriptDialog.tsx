import {Dialog, DialogBody, DialogContent, DialogHeader, DialogMain} from '@/components/Dialog';
import useTranscriptDialog from '@/pages/platform/cluster-element-editor/ai-agent-evals/components/runs/hooks/useTranscriptDialog';
import {AlertCircleIcon, BotIcon, Loader2Icon, UserIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

interface TranscriptDialogProps {
    onClose: () => void;
    resultId: string;
    scenarioName: string;
}

const TranscriptDialog = ({onClose, resultId, scenarioName}: TranscriptDialogProps) => {
    const {error, groupedTurns, isLoading, transcriptData} = useTranscriptDialog(resultId);

    return (
        <Dialog onOpenChange={(open) => !open && onClose()} open={true}>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader
                        description="Conversation transcript for this scenario result."
                        title={`Conversation Transcript - ${scenarioName}`}
                    />

                    <DialogBody>
                        {isLoading && (
                            <div className="flex items-center justify-center py-8">
                                <Loader2Icon className="size-5 animate-spin text-gray-400" />

                                <span className="ml-2 text-sm text-content-neutral-secondary">
                                    Loading transcript...
                                </span>
                            </div>
                        )}

                        {!!error && (
                            <div className="flex items-center gap-2 rounded-md border border-red-200 bg-red-50 px-4 py-3">
                                <AlertCircleIcon className="size-4 text-red-500" />

                                <span className="text-sm text-red-600">Failed to load transcript.</span>
                            </div>
                        )}

                        {!isLoading && !error && !transcriptData && (
                            <div className="rounded-md border border-border/50 bg-gray-50 px-4 py-3">
                                <div className="text-sm text-content-neutral-secondary">
                                    No transcript data available.
                                </div>
                            </div>
                        )}

                        {transcriptData && (
                            <div className="space-y-4">
                                {groupedTurns.map((turn) => (
                                    <div className="space-y-2" key={turn.turnIndex}>
                                        {groupedTurns.length > 1 && (
                                            <div className="text-xs font-medium text-gray-400">
                                                Turn {turn.turnIndex}
                                            </div>
                                        )}

                                        {turn.userMessage && (
                                            <div className="rounded-lg border border-blue-100 bg-blue-50/50 px-3 py-2.5">
                                                <div className="mb-1.5 flex items-center gap-1.5">
                                                    <UserIcon className="size-3.5 text-blue-600" />

                                                    <span className="text-xs font-semibold text-blue-700">User</span>
                                                </div>

                                                <div className="text-sm whitespace-pre-wrap text-gray-800">
                                                    {turn.userMessage.content}
                                                </div>
                                            </div>
                                        )}

                                        {turn.assistantMessage && (
                                            <div className="rounded-lg border border-gray-200 bg-gray-50/50 px-3 py-2.5">
                                                <div className="mb-1.5 flex items-center gap-1.5">
                                                    <BotIcon className="size-3.5 text-gray-600" />

                                                    <span className="text-xs font-semibold text-content-neutral-primary">
                                                        Assistant
                                                    </span>
                                                </div>

                                                <div className="text-sm whitespace-pre-wrap text-gray-800">
                                                    {turn.assistantMessage.content}
                                                </div>

                                                {turn.assistantMessage.agentReplies &&
                                                    turn.assistantMessage.agentReplies.length > 0 && (
                                                        <div className="mt-2 space-y-1.5">
                                                            {turn.assistantMessage.agentReplies.map(
                                                                (agentReply, agentReplyIndex) => (
                                                                    <details
                                                                        className="rounded border border-gray-200 bg-white"
                                                                        key={agentReplyIndex}
                                                                    >
                                                                        <summary className="cursor-pointer px-2.5 py-1.5 text-xs font-medium text-gray-600 hover:text-gray-800">
                                                                            Agent: {agentReply.agentName}
                                                                        </summary>

                                                                        <div className="border-t border-gray-100 px-2.5 py-2 text-xs whitespace-pre-wrap text-content-neutral-primary">
                                                                            {agentReply.reply}
                                                                        </div>
                                                                    </details>
                                                                )
                                                            )}
                                                        </div>
                                                    )}

                                                {turn.assistantMessage.toolCalls &&
                                                    turn.assistantMessage.toolCalls.length > 0 && (
                                                        <div className="mt-2 space-y-1.5">
                                                            {turn.assistantMessage.toolCalls.map(
                                                                (toolCall, toolCallIndex) => (
                                                                    <details
                                                                        className="rounded border border-gray-200 bg-white"
                                                                        key={toolCallIndex}
                                                                    >
                                                                        <summary
                                                                            className={twMerge(
                                                                                'cursor-pointer px-2.5 py-1.5 text-xs font-medium text-gray-600',
                                                                                'hover:text-gray-800'
                                                                            )}
                                                                        >
                                                                            {toolCall.agentName
                                                                                ? `Tool: ${toolCall.toolName} (${toolCall.agentName})`
                                                                                : `Tool: ${toolCall.toolName}`}
                                                                        </summary>

                                                                        <div className="space-y-1 border-t border-gray-100 px-2.5 py-2">
                                                                            {toolCall.input && (
                                                                                <div>
                                                                                    <div className="text-[10px] font-medium tracking-wide text-gray-400 uppercase">
                                                                                        Input
                                                                                    </div>

                                                                                    <pre className="mt-0.5 overflow-x-auto rounded bg-surface-neutral-secondary p-1.5 font-mono text-xs break-all whitespace-pre-wrap text-content-neutral-primary">
                                                                                        {toolCall.input}
                                                                                    </pre>
                                                                                </div>
                                                                            )}

                                                                            {toolCall.output && (
                                                                                <div>
                                                                                    <div className="text-[10px] font-medium tracking-wide text-gray-400 uppercase">
                                                                                        Output
                                                                                    </div>

                                                                                    <pre className="mt-0.5 overflow-x-auto rounded bg-surface-neutral-secondary p-1.5 font-mono text-xs break-all whitespace-pre-wrap text-content-neutral-primary">
                                                                                        {toolCall.output}
                                                                                    </pre>
                                                                                </div>
                                                                            )}
                                                                        </div>
                                                                    </details>
                                                                )
                                                            )}
                                                        </div>
                                                    )}
                                            </div>
                                        )}
                                    </div>
                                ))}

                                {transcriptData.expectedOutput && (
                                    <div className="rounded-lg border border-amber-200 bg-amber-50/50 px-3 py-2.5">
                                        <div className="mb-1 text-xs font-semibold text-amber-700">Expected Output</div>

                                        <div className="text-sm whitespace-pre-wrap text-content-neutral-primary">
                                            {transcriptData.expectedOutput}
                                        </div>
                                    </div>
                                )}
                            </div>
                        )}
                    </DialogBody>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default TranscriptDialog;
