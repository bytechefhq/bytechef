import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {GalleryProjectTemplateI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {AlertTriangleIcon, CircleCheckIcon, PlugIcon} from 'lucide-react';
import {useId} from 'react';
import {Link, useLocation} from 'react-router-dom';

const MAX_VISIBLE_APPS = 6;
const MAX_VISIBLE_CATEGORIES = 2;

interface ProjectTemplateCardProps {
    /** Workspace projects with the template's name: a name match, since nothing records which template a project came from. */
    existingProjectCount: number;
    template: GalleryProjectTemplateI;
}

const ProjectTemplateCard = ({existingProjectCount, template}: ProjectTemplateCardProps) => {
    const {search} = useLocation();
    const id = useId();

    const titleId = `${id}-title`;
    const descriptionId = `${id}-description`;
    const detailsId = `${id}-details`;

    const hasAppOverflow = template.apps.length > MAX_VISIBLE_APPS;
    const visibleApps = hasAppOverflow ? template.apps.slice(0, MAX_VISIBLE_APPS - 1) : template.apps;
    const hiddenApps = hasAppOverflow ? template.apps.slice(MAX_VISIBLE_APPS - 1) : [];

    // The category often repeats the name ("Getting started"); it adds nothing there.
    const categoryLabels = template.categoryLabels.filter(
        (categoryLabel) => categoryLabel.toLowerCase() !== template.name.toLowerCase()
    );
    const shownCategories = categoryLabels.slice(0, MAX_VISIBLE_CATEGORIES).join(', ');
    const moreCategories =
        categoryLabels.length > MAX_VISIBLE_CATEGORIES ? ` +${categoryLabels.length - MAX_VISIBLE_CATEGORIES}` : '';
    const workflowsLabel = template.workflowCount === 1 ? '1 workflow' : `${template.workflowCount} workflows`;
    const meta = shownCategories ? `${workflowsLabel} · ${shownCategories}${moreCategories}` : workflowsLabel;

    const existingProjectsLabel =
        existingProjectCount === 1
            ? `1 project named “${template.name}”`
            : `${existingProjectCount} projects named “${template.name}”`;

    return (
        <Link
            aria-describedby={template.description ? `${descriptionId} ${detailsId}` : detailsId}
            aria-labelledby={titleId}
            className="flex h-full flex-col gap-3 rounded-lg border border-stroke-neutral-secondary bg-surface-neutral-primary p-5 hover:border-stroke-neutral-tertiary hover:shadow-sm focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
            state={{templatesSearch: search}}
            to={template.id}
        >
            <div className="flex flex-col gap-0.5">
                <h2 className="line-clamp-2 text-base font-semibold text-content-neutral-primary" id={titleId}>
                    {template.name}
                </h2>

                <span className="text-sm text-content-neutral-secondary">{meta}</span>
            </div>

            {template.description && (
                <p className="line-clamp-3 text-sm text-content-neutral-secondary" id={descriptionId}>
                    {template.description}
                </p>
            )}

            {template.apps.length > 0 && (
                <div aria-hidden="true" className="flex items-center gap-2.5">
                    {visibleApps.map((app) => (
                        <span className="inline-flex" key={app.name} title={app.title}>
                            {app.icon && <LazyLoadSVG className="size-[18px]" src={app.icon} />}
                        </span>
                    ))}

                    {hasAppOverflow && (
                        <span
                            className="rounded-full bg-surface-neutral-secondary px-1.5 text-xs leading-5 text-content-neutral-secondary"
                            title={hiddenApps.map((app) => app.title).join(', ')}
                        >
                            +{hiddenApps.length}
                        </span>
                    )}
                </div>
            )}

            <div
                className="mt-auto flex flex-wrap items-center justify-between gap-x-3 gap-y-2 border-t border-stroke-neutral-secondary pt-3 text-sm"
                id={detailsId}
            >
                {template.apps.length > 0 && (
                    <span className="sr-only">{`Uses ${template.apps.map((app) => app.title).join(', ')}.`}</span>
                )}

                {template.requiredConnections.length === 0 ? (
                    <span className="inline-flex items-center gap-1.5 text-content-success-primary">
                        <CircleCheckIcon aria-hidden="true" className="size-3.5 shrink-0" />
                        No connections needed
                    </span>
                ) : (
                    <span className="inline-flex min-w-0 items-center gap-1.5 text-content-neutral-secondary">
                        <PlugIcon aria-hidden="true" className="size-3.5 shrink-0" />

                        <span className="truncate" title={template.requiredConnections.join(', ')}>
                            {`Needs: ${template.requiredConnections.join(', ')}`}
                        </span>
                    </span>
                )}

                {existingProjectCount > 0 && (
                    <span className="inline-flex min-w-0 items-center gap-1.5 text-content-neutral-secondary">
                        <AlertTriangleIcon
                            aria-hidden="true"
                            className="size-3.5 shrink-0 text-content-warning-primary"
                        />

                        <span className="truncate">{existingProjectsLabel}</span>
                    </span>
                )}
            </div>
        </Link>
    );
};

export default ProjectTemplateCard;
