import {Button} from '@/components/ui/button';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {useUpdateWorkspaceSystemPromptMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

export const MAX_SYSTEM_PROMPT_LENGTH = 4000;

interface SystemPromptFormProps {
    savedPrompt: string;
    workspaceId: string;
}

const SystemPromptForm = ({savedPrompt, workspaceId}: SystemPromptFormProps) => {
    const [prompt, setPrompt] = useState(savedPrompt);

    const queryClient = useQueryClient();

    const updateWorkspaceSystemPromptMutation = useUpdateWorkspaceSystemPromptMutation({
        onSuccess: async () => {
            await queryClient.invalidateQueries({queryKey: ['WorkspaceSystemPrompt']});

            toast.success('System prompt saved');
        },
    });

    const strippedPrompt = prompt.trim();

    const changed = strippedPrompt !== savedPrompt;
    const pending = updateWorkspaceSystemPromptMutation.isPending;
    const tooLong = strippedPrompt.length > MAX_SYSTEM_PROMPT_LENGTH;

    const handleSave = () => {
        updateWorkspaceSystemPromptMutation.mutate({input: {prompt: strippedPrompt, workspaceId}});
    };

    return (
        <div className="flex w-full flex-1 flex-col gap-4 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
            <div className="flex flex-col gap-2">
                <Label htmlFor="system-prompt">System prompt</Label>

                <p className="text-sm text-content-neutral-secondary" id="system-prompt-description">
                    AI Agent steps in this workspace get this text with every model call, after their own system prompt.
                    Workflows of connected users do not get it. The text is visible in run logs, so do not put secrets
                    here.
                </p>

                <Textarea
                    aria-describedby="system-prompt-description system-prompt-length"
                    aria-invalid={tooLong}
                    className="min-h-60"
                    disabled={pending}
                    id="system-prompt"
                    onChange={(event) => setPrompt(event.target.value)}
                    placeholder="Example: Always answer in German. Our fiscal year starts in February."
                    value={prompt}
                />

                <span
                    className={twMerge(
                        'text-sm text-content-neutral-secondary',
                        tooLong && 'text-content-destructive-primary'
                    )}
                    id="system-prompt-length"
                >
                    {strippedPrompt.length} / {MAX_SYSTEM_PROMPT_LENGTH} characters
                </span>
            </div>

            <div className="flex justify-end gap-2">
                <Button
                    disabled={!changed || pending}
                    onClick={() => setPrompt(savedPrompt)}
                    size="sm"
                    variant="outline"
                >
                    Cancel
                </Button>

                <Button disabled={!changed || pending || tooLong} onClick={handleSave} size="sm">
                    Save
                </Button>
            </div>
        </div>
    );
};

export default SystemPromptForm;
