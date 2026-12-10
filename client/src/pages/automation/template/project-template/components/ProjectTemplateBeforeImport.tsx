import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {AlertTriangleIcon, CircleCheckIcon, PlugIcon} from 'lucide-react';
import {useId} from 'react';
import {Link} from 'react-router-dom';

export interface RequiredConnectionI {
    componentName: string;
    /** Connections the workspace has for this app in the current environment; undefined while they load. */
    connectionCount?: number;
    icon?: string | null;
    title: string;
}

interface ProjectTemplateBeforeImportProps {
    environmentName?: string;
    existingProjectCount: number;
    projectName?: string;
    requiredConnections: RequiredConnectionI[];
}

const ProjectTemplateBeforeImport = ({
    environmentName,
    existingProjectCount,
    projectName,
    requiredConnections,
}: ProjectTemplateBeforeImportProps) => {
    const headingId = useId();

    const hasUnconnectedApp = requiredConnections.some(
        (requiredConnection) => requiredConnection.connectionCount === 0
    );

    return (
        <section aria-labelledby={headingId} className="flex flex-col gap-2">
            <h2 className="text-sm font-semibold text-content-neutral-primary" id={headingId}>
                Before you import
            </h2>

            {requiredConnections.length === 0 ? (
                <div className="flex gap-2.5 rounded-lg bg-surface-success-secondary px-3 py-2.5">
                    <CircleCheckIcon className="mt-px size-[18px] shrink-0 text-content-success-primary" />

                    <div className="flex flex-col gap-0.5">
                        <span className="text-sm font-semibold text-content-neutral-primary">
                            No connections needed
                        </span>

                        <span className="text-xs text-content-neutral-secondary dark:text-content-neutral-primary">
                            Every step runs without credentials.
                        </span>
                    </div>
                </div>
            ) : (
                <div className="flex flex-col gap-1.5">
                    <ul className="divide-y divide-stroke-neutral-secondary rounded-lg border border-stroke-neutral-secondary">
                        {requiredConnections.map((requiredConnection) => (
                            <li
                                className="flex items-center gap-2.5 px-3 py-2.5"
                                key={requiredConnection.componentName}
                            >
                                {requiredConnection.icon ? (
                                    <LazyLoadSVG className="size-[18px] shrink-0" src={requiredConnection.icon} />
                                ) : (
                                    <PlugIcon className="size-[18px] shrink-0 text-content-neutral-secondary" />
                                )}

                                <span className="min-w-0 flex-1 truncate text-sm font-semibold text-content-neutral-primary">
                                    {requiredConnection.title}
                                </span>

                                {requiredConnection.connectionCount === 0 && (
                                    <span className="text-right text-xs text-content-neutral-secondary">
                                        Not connected yet · set it up after import
                                    </span>
                                )}

                                {!!requiredConnection.connectionCount && (
                                    <span className="inline-flex items-center gap-1 text-right text-xs text-content-success-primary">
                                        <CircleCheckIcon className="size-3.5 shrink-0" />

                                        {requiredConnection.connectionCount === 1
                                            ? '1 connection'
                                            : `${requiredConnection.connectionCount} connections`}

                                        {environmentName && ` in ${environmentName}`}
                                    </span>
                                )}
                            </li>
                        ))}
                    </ul>

                    {hasUnconnectedApp && (
                        <p className="text-xs text-content-neutral-secondary">
                            Steps that use an app without a connection won&apos;t run until you add one.
                        </p>
                    )}
                </div>
            )}

            {existingProjectCount > 0 && (
                <div className="flex gap-2.5 rounded-lg bg-surface-warning-secondary px-3 py-2.5" role="status">
                    <AlertTriangleIcon className="mt-px size-[18px] shrink-0 text-content-warning-primary" />

                    <div className="flex flex-col gap-0.5">
                        <span className="text-sm font-semibold text-content-neutral-primary">
                            {existingProjectCount === 1
                                ? `You already have a project named “${projectName}”`
                                : `You already have ${existingProjectCount} projects named “${projectName}”`}
                        </span>

                        <span className="flex flex-wrap gap-x-1 text-xs text-content-neutral-secondary dark:text-content-neutral-primary">
                            Importing creates another one.
                            <Link
                                className="text-content-brand-primary underline-offset-2 hover:underline"
                                to="/automation/projects"
                            >
                                Open Projects
                            </Link>
                        </span>
                    </div>
                </div>
            )}
        </section>
    );
};

export default ProjectTemplateBeforeImport;
