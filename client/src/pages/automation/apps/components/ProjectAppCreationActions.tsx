import Button from '@/components/Button/Button';
import AppDialog from '@/pages/automation/apps/components/AppDialog';
import useCanCreateApps from '@/pages/automation/apps/hooks/useCanCreateApps';
import getAppPath from '@/pages/automation/apps/utils/getAppPath';
import {Project} from '@/shared/middleware/automation/configuration';
import {PlusIcon} from 'lucide-react';
import {useState} from 'react';
import {useNavigate} from 'react-router-dom';

interface ProjectAppCreationActionsProps {
    placement: 'emptyState' | 'sidebar' | 'tabRow';
    project: Project;
}

const ProjectAppCreationActions = ({placement, project}: ProjectAppCreationActionsProps) => {
    const [showAppDialog, setShowAppDialog] = useState(false);

    const navigate = useNavigate();

    const canCreateApps = useCanCreateApps(project.workspaceId);

    const compact = placement === 'tabRow';

    const appDialog = showAppDialog && (
        <AppDialog
            onCreated={(app) => navigate(getAppPath(app))}
            onOpenChange={setShowAppDialog}
            open={showAppDialog}
            projectId={String(project.id)}
        />
    );

    if (!canCreateApps) {
        return null;
    }

    if (placement === 'sidebar') {
        return (
            <>
                <Button
                    className="w-full [&_svg]:size-5"
                    icon={<PlusIcon />}
                    label="New App"
                    onClick={() => setShowAppDialog(true)}
                    variant="secondary"
                />

                {appDialog}
            </>
        );
    }

    return (
        <>
            <Button
                aria-label={compact ? 'New App' : 'Create App'}
                className={compact ? undefined : 'mx-auto'}
                onClick={(event) => {
                    event.stopPropagation();

                    setShowAppDialog(true);
                }}
                size={compact ? 'sm' : undefined}
                variant={compact ? 'outline' : 'default'}
            >
                {compact ? 'New App' : 'Create App'}
            </Button>

            {appDialog}
        </>
    );
};

export default ProjectAppCreationActions;
