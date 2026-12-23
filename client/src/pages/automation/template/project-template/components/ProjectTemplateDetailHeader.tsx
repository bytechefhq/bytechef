import Button from '@/components/Button/Button';
import {ArrowLeftIcon, Loader2Icon} from 'lucide-react';
import {Link, To} from 'react-router-dom';

interface ProjectTemplateDetailHeaderProps {
    authorName?: string | null;
    backTo: To;
    importPending: boolean;
    importRefusal?: string;
    onImport: () => void;
    projectName?: string;
    workflowCount: number;
    workspaceName?: string;
}

const ProjectTemplateDetailHeader = ({
    authorName,
    backTo,
    importPending,
    importRefusal,
    onImport,
    projectName,
    workflowCount,
    workspaceName,
}: ProjectTemplateDetailHeaderProps) => {
    const workflowsLabel = workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`;

    const importingLabel = workflowCount > 0 ? `Importing ${workflowsLabel}…` : 'Importing…';

    return (
        <header className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-3 md:px-6">
            <div className="flex min-w-0 flex-col gap-0.5">
                <Link
                    className="inline-flex w-fit items-center gap-1 rounded-sm text-sm text-content-neutral-secondary hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                    to={backTo}
                >
                    <ArrowLeftIcon className="size-3.5" />
                    Project templates
                </Link>

                <div className="flex flex-wrap items-baseline gap-x-3 gap-y-0.5">
                    <h1 className="text-lg font-semibold tracking-tight text-content-neutral-primary">{projectName}</h1>

                    <span className="text-sm text-content-neutral-secondary">
                        {workflowsLabel}

                        {authorName && ` · by ${authorName}`}
                    </span>
                </div>
            </div>

            <div className="flex w-full flex-col-reverse gap-2 sm:w-auto sm:flex-row sm:items-center sm:gap-4">
                <p className="text-center text-sm text-content-neutral-secondary sm:text-left">
                    {importRefusal ||
                        (workspaceName ? (
                            <>
                                Creates a new project in{' '}
                                <span className="font-semibold text-content-neutral-primary">{workspaceName}</span>
                            </>
                        ) : (
                            'Creates a new project in your current workspace'
                        ))}
                </p>

                <Button
                    className="h-11 sm:h-9"
                    disabled={importPending || !!importRefusal}
                    icon={importPending ? <Loader2Icon className="animate-spin" /> : undefined}
                    label={importPending ? importingLabel : 'Import now'}
                    onClick={onImport}
                />
            </div>
        </header>
    );
};

export default ProjectTemplateDetailHeader;
