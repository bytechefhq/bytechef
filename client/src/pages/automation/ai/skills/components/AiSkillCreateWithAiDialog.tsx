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
import useAiSkillCreateWithAiForm from '@/pages/automation/ai/skills/hooks/useAiSkillCreateWithAiForm';
import {SparklesIcon} from 'lucide-react';
import {KeyboardEvent} from 'react';

interface AiSkillCreateWithAiDialogProps {
    onCreated: (createdSkillId: string, prompt: string) => void;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const AiSkillCreateWithAiDialog = ({onCreated, onOpenChange, open}: AiSkillCreateWithAiDialogProps) => {
    const {canCreate, handleCreate, isPending, prompt, setPrompt} = useAiSkillCreateWithAiForm({
        onSuccess: (createdSkillId, submittedPrompt) => {
            onOpenChange(false);
            onCreated(createdSkillId, submittedPrompt);
        },
    });

    const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
        if (event.key === 'Enter' && (event.metaKey || event.ctrlKey) && canCreate) {
            event.preventDefault();

            handleCreate();
        }
    };

    return (
        <Dialog onOpenChange={onOpenChange} open={open}>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader
                        description="Describe what the skill should do. Copilot builds it and stays open so you can keep refining it."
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
                            disabled={!canCreate}
                            label={isPending ? 'Creating...' : 'Create'}
                            onClick={handleCreate}
                        />
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiSkillCreateWithAiDialog;
