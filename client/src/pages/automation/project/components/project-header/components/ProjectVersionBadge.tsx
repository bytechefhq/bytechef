import Badge from '@/components/Badge/Badge';
import {Project, ProjectStatus} from '@/shared/middleware/automation/configuration';
import {twMerge} from 'tailwind-merge';

interface ProjectVersionBadgeProps {
    className?: string;
    project: Project;
}

const ProjectVersionBadge = ({className, project}: ProjectVersionBadgeProps) => {
    const showPublishedVersion =
        !!(project.lastPublishedDate && project.lastProjectVersion) && project.unpublishedChanges === false;

    return (
        <Badge
            className={twMerge('flex shrink-0 space-x-1 border-transparent', className)}
            styleType={
                showPublishedVersion || project.lastStatus === ProjectStatus.Published
                    ? 'success-outline'
                    : 'secondary-filled'
            }
            weight="semibold"
        >
            <span>V{showPublishedVersion ? project.lastProjectVersion! - 1 : project.lastProjectVersion}</span>

            <span>{showPublishedVersion ? ProjectStatus.Published : project.lastStatus}</span>
        </Badge>
    );
};

export default ProjectVersionBadge;
