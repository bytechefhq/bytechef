import {
    TemplateAppIcons,
    TemplateConnectionStatusI,
    TemplateDetails,
    getTemplateMeta,
} from '@/pages/automation/templates/project-templates/components/ProjectTemplateCardParts';
import {GalleryProjectTemplateI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {ArrowRightIcon} from 'lucide-react';
import {useId} from 'react';
import {Link, useLocation} from 'react-router-dom';

const FALLBACK_MAX_VISIBLE_APPS = 8;

interface ProjectTemplateFeaturedCardProps extends TemplateConnectionStatusI {
    existingProjectCount: number;
    template: GalleryProjectTemplateI;
}

/**
 * A template marked as featured, shown wide above the grid: what it is on the left, its workflows on the right, so a
 * builder can see what they'd get before opening it.
 */
const ProjectTemplateFeaturedCard = ({
    environmentName,
    existingProjectCount,
    missingConnectionCount,
    template,
}: ProjectTemplateFeaturedCardProps) => {
    const {search} = useLocation();
    const id = useId();

    const titleId = `${id}-title`;
    const descriptionId = `${id}-description`;
    const detailsId = `${id}-details`;
    const workflowsId = `${id}-workflows`;

    return (
        <Link
            aria-describedby={[template.description && descriptionId, detailsId, workflowsId].filter(Boolean).join(' ')}
            aria-labelledby={titleId}
            className="grid gap-6 rounded-lg border border-stroke-brand-secondary bg-surface-neutral-primary p-6 hover:border-stroke-brand-secondary-hover hover:shadow-sm focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none lg:grid-cols-[minmax(0,1fr)_minmax(0,1fr)]"
            state={{templatesSearch: search}}
            to={template.id}
        >
            <div className="flex flex-col gap-3">
                <div className="flex flex-col gap-0.5">
                    <h3 className="text-xl font-semibold tracking-tight text-content-neutral-primary" id={titleId}>
                        {template.name}
                    </h3>

                    <span className="text-sm text-content-neutral-secondary">{getTemplateMeta(template)}</span>
                </div>

                {template.description && (
                    <p className="max-w-prose text-sm text-content-neutral-secondary" id={descriptionId}>
                        {template.description}
                    </p>
                )}

                <TemplateAppIcons apps={template.apps} fallbackMaxVisible={FALLBACK_MAX_VISIBLE_APPS} />

                <TemplateDetails
                    environmentName={environmentName}
                    existingProjectCount={existingProjectCount}
                    id={detailsId}
                    missingConnectionCount={missingConnectionCount}
                    template={template}
                />

                <span
                    aria-hidden="true"
                    className="mt-auto inline-flex items-center gap-1 pt-1 text-sm font-medium text-content-brand-primary"
                >
                    View template
                    <ArrowRightIcon className="size-4" />
                </span>
            </div>

            {template.workflowLabels.length > 0 && (
                <div className="rounded-md bg-surface-main p-4" id={workflowsId}>
                    <h4 className="mb-2 text-sm font-semibold text-content-neutral-primary">What&apos;s inside</h4>

                    <ol className="grid list-inside list-decimal gap-x-6 gap-y-1.5 text-sm text-content-neutral-secondary marker:text-content-neutral-secondary sm:grid-cols-2">
                        {template.workflowLabels.map((workflowLabel, index) => (
                            <li key={`${index}-${workflowLabel}`}>{workflowLabel}</li>
                        ))}
                    </ol>
                </div>
            )}
        </Link>
    );
};

export default ProjectTemplateFeaturedCard;
