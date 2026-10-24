import Button from '@/components/Button/Button';
import DataSyncDialog from '@/pages/automation/data-syncs/components/DataSyncDialog';
import {Project} from '@/shared/middleware/automation/configuration';
import {PlusIcon} from 'lucide-react';
import {useState} from 'react';

interface ProjectDataSyncCreationActionsProps {
    placement: 'emptyState' | 'sidebar' | 'tabRow';
    project: Project;
}

const ProjectDataSyncCreationActions = ({placement, project}: ProjectDataSyncCreationActionsProps) => {
    const [showDataSyncDialog, setShowDataSyncDialog] = useState(false);

    if (project.codeWorkflow) {
        return null;
    }

    const compact = placement === 'tabRow';

    const dataSyncDialog = showDataSyncDialog && (
        <DataSyncDialog onOpenChange={setShowDataSyncDialog} open={showDataSyncDialog} projectId={project.id!} />
    );

    if (placement === 'sidebar') {
        return (
            <>
                <Button
                    className="w-full [&_svg]:size-5"
                    icon={<PlusIcon />}
                    label="New Data Sync"
                    onClick={() => setShowDataSyncDialog(true)}
                    variant="secondary"
                />

                {dataSyncDialog}
            </>
        );
    }

    return (
        <>
            <Button
                aria-label={compact ? 'New Data Sync' : 'Create Data Sync'}
                className={compact ? undefined : 'mx-auto'}
                onClick={(event) => {
                    event.stopPropagation();

                    setShowDataSyncDialog(true);
                }}
                size={compact ? 'sm' : undefined}
                variant={compact ? 'outline' : 'default'}
            >
                {compact ? 'New Data Sync' : 'Create Data Sync'}
            </Button>

            {dataSyncDialog}
        </>
    );
};

export default ProjectDataSyncCreationActions;
export type {ProjectDataSyncCreationActionsProps};
