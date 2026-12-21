import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import DataSyncsLeftSidebarDropdownMenu from '@/pages/automation/data-syncs/components/DataSyncsLeftSidebarDropdownMenu';
import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import getDataSyncPath from '@/pages/automation/data-syncs/utils/getDataSyncPath';
import {useMemo} from 'react';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

interface ProjectDataSyncsListDataSyncI {
    description?: string | null;
    id: string;
    lastModifiedDate?: string | null;
    projectId: string;
    title: string;
}

interface ProjectDataSyncsListProps {
    calculateTimeDifference: (date?: string) => string;
    currentDataSyncId?: string;
    emptyMessage: string;
    projectId: number;
}

interface ProjectDataSyncsListItemProps {
    calculateTimeDifference: (date?: string) => string;
    current: boolean;
    dataSync: ProjectDataSyncsListDataSyncI;
}

const ProjectDataSyncsListItem = ({calculateTimeDifference, current, dataSync}: ProjectDataSyncsListItemProps) => (
    <li
        className={twMerge(
            'flex w-full items-center justify-between gap-2 rounded-md border border-transparent pr-1 hover:bg-background',
            current && 'border-stroke-brand-primary bg-background'
        )}
    >
        <Link
            aria-current={current || undefined}
            className="flex min-w-0 flex-1 cursor-pointer items-center gap-2 overflow-hidden rounded-md py-2 pl-3 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
            to={getDataSyncPath(dataSync)}
        >
            <Tooltip>
                <TooltipTrigger asChild>
                    <div className="flex min-w-0 flex-col gap-1 text-start">
                        <span className="truncate overflow-hidden text-sm font-medium">{dataSync.title}</span>

                        <div className="flex gap-1 text-xs text-content-neutral-secondary">
                            <span>Modified</span>

                            <span>{calculateTimeDifference(dataSync.lastModifiedDate ?? undefined)}</span>
                        </div>
                    </div>
                </TooltipTrigger>

                {dataSync.title.length > 40 && <TooltipContent className="max-w-96">{dataSync.title}</TooltipContent>}
            </Tooltip>
        </Link>

        <DataSyncsLeftSidebarDropdownMenu current={current} dataSync={dataSync} />
    </li>
);

const ProjectDataSyncsList = ({
    calculateTimeDifference,
    currentDataSyncId,
    emptyMessage,
    projectId,
}: ProjectDataSyncsListProps) => {
    const {dataSyncs} = useDataSyncs();

    const projectDataSyncs = useMemo(
        () => dataSyncs.filter((dataSync) => projectId === 0 || +dataSync.projectId === projectId),
        [dataSyncs, projectId]
    );

    if (projectDataSyncs.length === 0) {
        return <span className="w-full py-2 text-sm text-muted-foreground">{emptyMessage}</span>;
    }

    return (
        <ul className="flex flex-col gap-2">
            {projectDataSyncs.map((dataSync) => (
                <ProjectDataSyncsListItem
                    calculateTimeDifference={calculateTimeDifference}
                    current={dataSync.id === currentDataSyncId}
                    dataSync={dataSync}
                    key={dataSync.id}
                />
            ))}
        </ul>
    );
};

export default ProjectDataSyncsList;
