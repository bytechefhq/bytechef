import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import AiSkillCreateWithAiDialog from '@/pages/automation/ai/skills/components/AiSkillCreateWithAiDialog';
import AiSkillUploadDialog from '@/pages/automation/ai/skills/components/AiSkillUploadDialog';
import AiSkillWriteDialog from '@/pages/automation/ai/skills/components/AiSkillWriteDialog';
import useAiSkillCreateWithAi from '@/pages/automation/ai/skills/hooks/useAiSkillCreateWithAi';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ChevronDownIcon, PencilIcon, SparklesIcon, UploadIcon} from 'lucide-react';
import {ReactNode, useState} from 'react';
import {useNavigate} from 'react-router-dom';

interface AiSkillsCreateDropdownProps {
    trigger?: ReactNode;
}

const AiSkillsCreateDropdown = ({trigger}: AiSkillsCreateDropdownProps = {}) => {
    const [createWithAiDialogKey, setCreateWithAiDialogKey] = useState(0);
    const [showCreateWithAiDialog, setShowCreateWithAiDialog] = useState(false);
    const [showUploadDialog, setShowUploadDialog] = useState(false);
    const [showWriteDialog, setShowWriteDialog] = useState(false);

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const navigate = useNavigate();

    const {createWithAi, isCreating} = useAiSkillCreateWithAi({
        onCreated: () => {
            setShowCreateWithAiDialog(false);
            setCreateWithAiDialogKey((key) => key + 1);
        },
    });

    const handleCreated = (createdSkillId: string | null) => {
        if (createdSkillId) {
            void navigate(`${AI_SKILLS_SETTINGS_PATH}/${createdSkillId}`);
        }
    };

    return (
        <>
            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    {trigger ?? (
                        <Button>
                            Create Skill
                            <ChevronDownIcon className="ml-1 size-4" />
                        </Button>
                    )}
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end" className="w-72">
                    {copilotEnabled && (
                        <DropdownMenuItem
                            className="flex flex-col items-start gap-0.5 p-3"
                            onClick={() => setShowCreateWithAiDialog(true)}
                        >
                            <div className="flex items-center gap-2 font-medium">
                                <SparklesIcon className="size-4" />
                                Create With AI
                            </div>

                            <span className="ml-6 text-xs text-content-neutral-secondary">
                                Describe the skill and let Copilot create it.
                            </span>
                        </DropdownMenuItem>
                    )}

                    <DropdownMenuItem
                        className="flex flex-col items-start gap-0.5 p-3"
                        onClick={() => setShowUploadDialog(true)}
                    >
                        <div className="flex items-center gap-2 font-medium">
                            <UploadIcon className="size-4" />
                            Upload Files
                        </div>

                        <span className="ml-6 text-xs text-content-neutral-secondary">
                            Upload a file to create a skill.
                        </span>
                    </DropdownMenuItem>

                    <DropdownMenuItem
                        className="flex flex-col items-start gap-0.5 p-3"
                        onClick={() => setShowWriteDialog(true)}
                    >
                        <div className="flex items-center gap-2 font-medium">
                            <PencilIcon className="size-4" />
                            Write Skill Instructions
                        </div>

                        <span className="ml-6 text-xs text-content-neutral-secondary">
                            Enter a name and description for the skill.
                        </span>
                    </DropdownMenuItem>
                </DropdownMenuContent>
            </DropdownMenu>

            <AiSkillCreateWithAiDialog
                isCreating={isCreating}
                key={createWithAiDialogKey}
                onOpenChange={setShowCreateWithAiDialog}
                onSubmit={createWithAi}
                open={showCreateWithAiDialog}
            />

            <AiSkillUploadDialog onCreated={handleCreated} onOpenChange={setShowUploadDialog} open={showUploadDialog} />

            <AiSkillWriteDialog onCreated={handleCreated} onOpenChange={setShowWriteDialog} open={showWriteDialog} />
        </>
    );
};

export default AiSkillsCreateDropdown;
