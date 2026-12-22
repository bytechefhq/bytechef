import {APP_KIND_LABELS} from '@/pages/automation/apps/constants';
import useWorkspaceApps from '@/pages/automation/apps/hooks/useWorkspaceApps';
import getAppPath from '@/pages/automation/apps/utils/getAppPath';
import {useMemo} from 'react';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

interface ProjectAppsListProps {
    calculateTimeDifference: (date?: string) => string;
    currentAppId?: string;
    emptyMessage: string;
    projectId: number;
}

const ProjectAppsList = ({calculateTimeDifference, currentAppId, emptyMessage, projectId}: ProjectAppsListProps) => {
    const {apps} = useWorkspaceApps();

    const projectApps = useMemo(
        () => apps.filter((app) => projectId === 0 || +app.projectId === projectId),
        [apps, projectId]
    );

    if (projectApps.length === 0) {
        return <span className="w-full py-2 text-sm text-muted-foreground">{emptyMessage}</span>;
    }

    return (
        <ul className="flex flex-col gap-2">
            {projectApps.map((app) => (
                <li
                    className={twMerge(
                        'group flex w-full items-center rounded-md border border-transparent pr-1 hover:bg-background',
                        app.id === currentAppId && 'border-stroke-brand-primary bg-background'
                    )}
                    key={app.id}
                >
                    <Link
                        className="flex min-w-0 flex-1 cursor-pointer flex-col gap-1 overflow-hidden py-3 pl-3 text-start"
                        to={getAppPath(app)}
                    >
                        <span className="truncate text-sm font-medium">{app.name}</span>

                        <div className="flex gap-1 text-xs text-content-neutral-secondary">
                            <span>{APP_KIND_LABELS[app.kind]}</span>

                            <span>·</span>

                            <span>Edited</span>

                            {calculateTimeDifference(app.lastModifiedDate ?? undefined)}
                        </div>
                    </Link>
                </li>
            ))}
        </ul>
    );
};

export default ProjectAppsList;
