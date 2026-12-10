import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {GalleryProjectTemplateI} from '@/pages/automation/templates/project-templates/utils/projectTemplateGallery';
import {AlertTriangleIcon, CircleCheckIcon, PlugIcon} from 'lucide-react';
import {useEffect, useRef, useState} from 'react';

const MAX_VISIBLE_CATEGORIES = 2;
const MAX_NAMED_CONNECTIONS = 2;

export interface TemplateConnectionStatusI {
    environmentName?: string;
    /** Required connections the workspace has none of in the current environment; undefined while unknown. */
    missingConnectionCount?: number;
}

/** "8 workflows · AI, Sales +1", leaving out a category that only repeats the template's name. */
export const getTemplateMeta = (template: GalleryProjectTemplateI) => {
    const categoryLabels = template.categoryLabels.filter(
        (categoryLabel) => categoryLabel.toLowerCase() !== template.name.toLowerCase()
    );
    const shownCategories = categoryLabels.slice(0, MAX_VISIBLE_CATEGORIES).join(', ');
    const moreCategories =
        categoryLabels.length > MAX_VISIBLE_CATEGORIES ? ` +${categoryLabels.length - MAX_VISIBLE_CATEGORIES}` : '';
    const workflowsLabel = template.workflowCount === 1 ? '1 workflow' : `${template.workflowCount} workflows`;

    return shownCategories ? `${workflowsLabel} · ${shownCategories}${moreCategories}` : workflowsLabel;
};

// Geometry of the icon row (size-[18px] icons, gap-2.5), used to work out how many icons fit on one line.
const APP_ICON_SIZE = 18;
const APP_ICON_GAP = 10;
const OVERFLOW_BADGE_WIDTH = 32;

/** How many icons the row shows: every app when they all fit, otherwise as many as fit beside the "+N" badge. */
export const getVisibleAppCount = (appCount: number, rowWidth: number, fallbackMaxVisible: number) => {
    if (rowWidth <= 0) {
        return appCount > fallbackMaxVisible ? fallbackMaxVisible - 1 : appCount;
    }

    const fittingCount = Math.floor((rowWidth + APP_ICON_GAP) / (APP_ICON_SIZE + APP_ICON_GAP));

    if (appCount <= fittingCount) {
        return appCount;
    }

    return Math.max(0, Math.floor((rowWidth - OVERFLOW_BADGE_WIDTH) / (APP_ICON_SIZE + APP_ICON_GAP)));
};

interface TemplateAppIconsProps {
    apps: GalleryProjectTemplateI['apps'];
    /** Used until the row's width is known (first render, or no ResizeObserver). */
    fallbackMaxVisible: number;
}

/**
 * App logos for sighted users, each with its name in a tooltip; every app shows when the row has room, the rest fold
 * into a "+N" badge. The names reach assistive technology through {@link TemplateDetails}.
 */
export const TemplateAppIcons = ({apps, fallbackMaxVisible}: TemplateAppIconsProps) => {
    const [rowWidth, setRowWidth] = useState(0);

    const rowRef = useRef<HTMLDivElement>(null);

    const visibleAppCount = getVisibleAppCount(apps.length, rowWidth, fallbackMaxVisible);
    const visibleApps = apps.slice(0, visibleAppCount);
    const hiddenApps = apps.slice(visibleAppCount);

    useEffect(() => {
        const row = rowRef.current;

        if (!row || typeof ResizeObserver === 'undefined') {
            return;
        }

        const resizeObserver = new ResizeObserver(([entry]) => setRowWidth(entry.contentRect.width));

        resizeObserver.observe(row);

        return () => resizeObserver.disconnect();
    }, []);

    if (apps.length === 0) {
        return null;
    }

    return (
        <div aria-hidden="true" className="flex w-full items-center gap-2.5 overflow-hidden" ref={rowRef}>
            {visibleApps.map((app) => (
                <Tooltip key={app.name}>
                    <TooltipTrigger asChild>
                        <span className="inline-flex shrink-0">
                            {app.icon && <LazyLoadSVG className="size-[18px]" src={app.icon} />}
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>{app.title}</TooltipContent>
                </Tooltip>
            ))}

            {hiddenApps.length > 0 && (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <span className="shrink-0 rounded-full bg-surface-neutral-secondary px-1.5 text-xs leading-5 text-content-neutral-secondary">
                            +{hiddenApps.length}
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>{hiddenApps.map((app) => app.title).join(', ')}</TooltipContent>
                </Tooltip>
            )}
        </div>
    );
};

const getConnectionStatusLabel = ({environmentName, missingConnectionCount}: TemplateConnectionStatusI) => {
    if (missingConnectionCount === undefined) {
        return undefined;
    }

    const where = environmentName ? ` in ${environmentName}` : '';

    if (missingConnectionCount === 0) {
        return `all set up${where}`;
    }

    return `${missingConnectionCount} not set up${where}`;
};

interface TemplateDetailsProps extends TemplateConnectionStatusI {
    /** Workspace projects with the template's name: a name match, since nothing records which template a project came from. */
    existingProjectCount: number;
    id: string;
    template: GalleryProjectTemplateI;
}

/** The facts to know before importing: apps used, connections needed, projects that already use the name. */
export const TemplateDetails = ({
    environmentName,
    existingProjectCount,
    id,
    missingConnectionCount,
    template,
}: TemplateDetailsProps) => {
    const connectionTitles = template.requiredConnections.map((requiredConnection) => requiredConnection.title);
    const namedConnections = connectionTitles.slice(0, MAX_NAMED_CONNECTIONS).join(', ');
    const moreConnections =
        connectionTitles.length > MAX_NAMED_CONNECTIONS ? ` +${connectionTitles.length - MAX_NAMED_CONNECTIONS}` : '';
    const connectionStatusLabel = getConnectionStatusLabel({environmentName, missingConnectionCount});

    const existingProjectsLabel =
        existingProjectCount === 1
            ? `1 project named “${template.name}”`
            : `${existingProjectCount} projects named “${template.name}”`;

    return (
        <div
            className="flex flex-wrap items-center justify-between gap-x-3 gap-y-2 border-t border-stroke-neutral-secondary pt-3 text-sm"
            id={id}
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

                    <span className="truncate" title={connectionTitles.join(', ')}>
                        {`Needs: ${namedConnections}${moreConnections}`}

                        {connectionStatusLabel && ` · ${connectionStatusLabel}`}
                    </span>

                    {moreConnections && <span className="sr-only">{`(${connectionTitles.join(', ')})`}</span>}
                </span>
            )}

            {existingProjectCount > 0 && (
                <span className="inline-flex min-w-0 items-center gap-1.5 text-content-neutral-secondary">
                    <AlertTriangleIcon aria-hidden="true" className="size-3.5 shrink-0 text-content-warning-primary" />

                    <span className="truncate">{existingProjectsLabel}</span>
                </span>
            )}
        </div>
    );
};
