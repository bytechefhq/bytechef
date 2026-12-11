import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {Loader2Icon, SparklesIcon} from 'lucide-react';
import {KeyboardEvent, useState} from 'react';

interface AiSkillCreateWithAiDialogProps {
    isCreating?: boolean;
    onOpenChange: (open: boolean) => void;
    onSubmit: (prompt: string) => void;
    open: boolean;
}

const AiSkillCreateWithAiDialog = ({
    isCreating = false,
    onOpenChange,
    onSubmit,
    open,
}: AiSkillCreateWithAiDialogProps) => {
    const [prompt, setPrompt] = useState('');

    const trimmedPrompt = prompt.trim();

    const handleCreate = () => {
        if (!trimmedPrompt || isCreating) {
            return;
        }

        onSubmit(trimmedPrompt);
    };

    const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
        if (event.key === 'Enter' && (event.metaKey || event.ctrlKey)) {
            event.preventDefault();

            handleCreate();
        }
    };

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader
                        description="Describe what the skill should do. Copilot writes and saves it, then opens it with Copilot ready for refinements."
                        icon={<SparklesIcon />}
                        title="Create Skill With AI"
                    />

                    <DialogBody>
                        <fieldset className="flex flex-col gap-1.5 border-0">
                            <Label htmlFor="skill-prompt">Prompt</Label>

                            <Textarea
                                autoFocus
                                className="max-h-[400px] min-h-[160px] overflow-y-auto"
                                id="skill-prompt"
                                onChange={(event) => setPrompt(event.target.value)}
                                onKeyDown={handleKeyDown}
                                placeholder="e.g. Summarize a support ticket thread into a short status update with next steps"
                                value={prompt}
                            />
                        </fieldset>
                    </DialogBody>

                    <DialogFooter>
                        <DialogCancelButton />

                        <Button
                            disabled={!trimmedPrompt || isCreating}
                            icon={isCreating ? <Loader2Icon className="animate-spin" /> : undefined}
                            label={isCreating ? 'Writing skill...' : 'Create'}
                            onClick={handleCreate}
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiSkillCreateWithAiDialog;
