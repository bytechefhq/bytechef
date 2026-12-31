import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import AiSkillImportDialog from '@/pages/automation/ai/skills/components/AiSkillImportDialog';
import AiSkillUploadDialog from '@/pages/automation/ai/skills/components/AiSkillUploadDialog';
import AiSkillWriteDialog from '@/pages/automation/ai/skills/components/AiSkillWriteDialog';
import {AI_SKILLS_SETTINGS_PATH, AI_SKILL_COMPOSER_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ChevronDownIcon, FolderGitIcon, PencilIcon, SparklesIcon, UploadIcon} from 'lucide-react';
import {ReactNode, useState} from 'react';
import {useNavigate} from 'react-router-dom';

interface AiSkillsCreateDropdownProps {
    trigger?: ReactNode;
}

const AiSkillsCreateDropdown = ({trigger}: AiSkillsCreateDropdownProps = {}) => {
    const [showImportDialog, setShowImportDialog] = useState(false);
    const [showUploadDialog, setShowUploadDialog] = useState(false);
    const [showWriteDialog, setShowWriteDialog] = useState(false);

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const navigate = useNavigate();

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
                            onClick={() => void navigate(AI_SKILL_COMPOSER_SETTINGS_PATH)}
                        >
                            <div className="flex items-center gap-2 font-medium">
                                <SparklesIcon className="size-4" />
                                Create With AI
                            </div>

                            <span className="ml-6 text-xs text-content-neutral-secondary">
                                Chat with Copilot to shape and save a new skill.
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

                    <DropdownMenuItem
                        className="flex flex-col items-start gap-0.5 p-3"
                        onClick={() => setShowImportDialog(true)}
                    >
                        <div className="flex items-center gap-2 font-medium">
                            <FolderGitIcon className="size-4" />
                            Import From GitHub
                        </div>

                        <span className="ml-6 text-xs text-content-neutral-secondary">
                            Choose skills from a repository.
                        </span>
                    </DropdownMenuItem>
                </DropdownMenuContent>
            </DropdownMenu>

            {showImportDialog && <AiSkillImportDialog onCreated={handleCreated} onOpenChange={setShowImportDialog} />}

            <AiSkillUploadDialog onCreated={handleCreated} onOpenChange={setShowUploadDialog} open={showUploadDialog} />

            <AiSkillWriteDialog onCreated={handleCreated} onOpenChange={setShowWriteDialog} open={showWriteDialog} />
        </>
    );
};

export default AiSkillsCreateDropdown;
