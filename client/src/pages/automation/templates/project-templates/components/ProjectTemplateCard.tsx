import {
    TemplateAppIcons,
    TemplateConnectionStatusI,
    TemplateDetails,
    getTemplateMeta,
} from '@/pages/automation/templates/project-templates/components/ProjectTemplateCardParts';
import {GalleryProjectTemplateI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {useId} from 'react';
import {Link, useLocation} from 'react-router-dom';

const FALLBACK_MAX_VISIBLE_APPS = 6;

interface ProjectTemplateCardProps extends TemplateConnectionStatusI {
    existingProjectCount: number;
    /** h3 when the grid sits under its own section heading (beside the featured section), h2 otherwise. */
    headingLevel?: 'h2' | 'h3';
    template: GalleryProjectTemplateI;
}

const ProjectTemplateCard = ({
    environmentName,
    existingProjectCount,
    headingLevel: Heading = 'h2',
    missingConnectionCount,
    template,
}: ProjectTemplateCardProps) => {
    const {search} = useLocation();
    const id = useId();

    const titleId = `${id}-title`;
    const descriptionId = `${id}-description`;
    const detailsId = `${id}-details`;

    return (
        <Link
            aria-describedby={template.description ? `${descriptionId} ${detailsId}` : detailsId}
            aria-labelledby={titleId}
            className="flex h-full flex-col gap-3 rounded-lg border border-stroke-neutral-secondary bg-surface-neutral-primary p-5 hover:border-stroke-neutral-tertiary hover:shadow-sm focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
            state={{templatesSearch: search}}
            to={template.id}
        >
            <div className="flex flex-col gap-0.5">
                <Heading className="line-clamp-2 text-base font-semibold text-content-neutral-primary" id={titleId}>
                    {template.name}
                </Heading>

                <span className="text-sm text-content-neutral-secondary">{getTemplateMeta(template)}</span>
            </div>

            {template.description && (
                <p className="line-clamp-4 text-sm text-content-neutral-secondary" id={descriptionId}>
                    {template.description}
                </p>
            )}

            <TemplateAppIcons apps={template.apps} fallbackMaxVisible={FALLBACK_MAX_VISIBLE_APPS} />

            <div className="mt-auto">
                <TemplateDetails
                    environmentName={environmentName}
                    existingProjectCount={existingProjectCount}
                    id={detailsId}
                    missingConnectionCount={missingConnectionCount}
                    template={template}
                />
            </div>
        </Link>
    );
};

export default ProjectTemplateCard;
