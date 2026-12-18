import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ProjectStatus} from '@/shared/middleware/automation/configuration';
import {useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {WorkflowIcon} from 'lucide-react';

interface WorkflowTabLabelProps {
    name: string;
    onClick: () => void;
    projectId: string;
}

const WorkflowTabLabel = ({name, onClick, projectId}: WorkflowTabLabelProps) => {
    const {data: project} = useGetProjectQuery(Number(projectId), undefined, Number(projectId) > 0);

    return (
        <Tooltip>
            <TooltipTrigger asChild>
                <button className="flex max-w-40 items-center gap-1" onClick={onClick} type="button">
                    <WorkflowIcon className="size-3.5 shrink-0" />

                    <span className="truncate">{name}</span>
                </button>
            </TooltipTrigger>

            <TooltipContent>
                <span className="inline-flex items-center gap-2">
                    {project && (
                        <>
                            <span>{project.name}</span>

                            {project.lastProjectVersion != null && (
                                <Badge
                                    className="flex space-x-1 bg-surface-neutral-primary"
                                    styleType={
                                        project.lastStatus === ProjectStatus.Published
                                            ? 'success-outline'
                                            : 'outline-outline'
                                    }
                                    weight="semibold"
                                >
                                    <span>V{project.lastProjectVersion}</span>

                                    <span>{project.lastStatus}</span>
                                </Badge>
                            )}

                            <span>/</span>
                        </>
                    )}

                    <span>{name}</span>
                </span>
            </TooltipContent>
        </Tooltip>
    );
};

export default WorkflowTabLabel;
