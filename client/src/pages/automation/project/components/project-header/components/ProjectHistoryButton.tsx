import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ProjectVersionHistorySheet from '@/pages/automation/project/components/ProjectVersionHistorySheet';
import {useSettingsMenu} from '@/pages/automation/project/components/project-header/components/settings-menu/hooks/useSettingsMenu';
import {Project} from '@/shared/middleware/automation/configuration';
import {HistoryIcon} from 'lucide-react';
import {useState} from 'react';

interface ProjectHistoryButtonProps {
    onProjectRestored?: (restoredProject: Project, projectVersion: number) => Promise<void> | void;
    project: Project;
}

interface ProjectHistoryProps extends ProjectHistoryButtonProps {
    onOpenChange: (open: boolean) => void;
}

const LABEL = 'Project History';

const ProjectHistory = ({onOpenChange, onProjectRestored, project}: ProjectHistoryProps) => {
    const {
        deleteProjectVersionPending,
        handleDeleteProjectVersion,
        handleRestoreProjectVersion,
        projectVersions,
        restoreProjectVersionPending,
    } = useSettingsMenu({onProjectRestored, project});

    if (!projectVersions) {
        return null;
    }

    return (
        <ProjectVersionHistorySheet
            deleteProjectVersionPending={deleteProjectVersionPending}
            onDeleteProjectVersion={handleDeleteProjectVersion}
            onRestoreProjectVersion={handleRestoreProjectVersion}
            onSheetOpenChange={onOpenChange}
            projectId={project.id!}
            projectVersions={projectVersions}
            restoreProjectVersionPending={restoreProjectVersionPending}
            sheetOpen
            unpublishedChanges={project.unpublishedChanges}
        />
    );
};

const ProjectHistoryButton = ({onProjectRestored, project}: ProjectHistoryButtonProps) => {
    const [open, setOpen] = useState(false);

    return (
        <>
            <Tooltip>
                <TooltipTrigger asChild>
                    <Button
                        aria-label={LABEL}
                        icon={<HistoryIcon />}
                        onClick={() => setOpen(true)}
                        size="icon"
                        variant="ghost"
                    />
                </TooltipTrigger>

                <TooltipContent>{LABEL}</TooltipContent>
            </Tooltip>

            {open && <ProjectHistory onOpenChange={setOpen} onProjectRestored={onProjectRestored} project={project} />}
        </>
    );
};

export default ProjectHistoryButton;
