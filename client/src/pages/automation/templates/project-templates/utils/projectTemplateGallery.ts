import {getTemplateCategoryLabel} from '@/pages/automation/templates/constants/templateCategories';
import {PreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';

type PreBuiltProjectTemplateType = PreBuiltProjectTemplatesQuery['preBuiltProjectTemplates'][number];

export interface GalleryTemplateAppI {
    icon?: string | null;
    name: string;
    title: string;
}

export interface GalleryRequiredConnectionI {
    componentName: string;
    title: string;
}

export interface GalleryProjectTemplateI {
    /** Every app the template's workflows use, each once. */
    apps: GalleryTemplateAppI[];
    categoryIds: string[];
    categoryLabels: string[];
    description?: string | null;
    /** Marked in the template's template.json; the gallery highlights it while nothing is filtered. */
    featured: boolean;
    id: string;
    name: string;
    /** Apps that cannot run without a connection; an app with optional authentication is not listed. */
    requiredConnections: GalleryRequiredConnectionI[];
    workflowCount: number;
    workflowLabels: string[];
}

export interface SearchableTemplateI {
    apps: Pick<GalleryTemplateAppI, 'title'>[];
    categoryLabels: string[];
    description?: string | null;
    name: string;
}

export type CategorizedTemplateType = Pick<GalleryProjectTemplateI, 'categoryIds' | 'categoryLabels'>;

export interface GalleryCategoryI {
    /** Templates in this category that match the current search. */
    count: number;
    id: string;
    label: string;
}

const GETTING_STARTED_CATEGORY_ID = 'getting-started';

export const toGalleryProjectTemplate = (template: PreBuiltProjectTemplateType): GalleryProjectTemplateI => {
    const appsByName = new Map<string, GalleryTemplateAppI>();
    const requiredConnections = new Map<string, GalleryRequiredConnectionI>();

    template.components
        .flatMap((workflowComponents) => workflowComponents.value)
        .forEach((component) => {
            if (!component) {
                return;
            }

            const title = component.title || component.name;

            if (!appsByName.has(component.name)) {
                appsByName.set(component.name, {icon: component.icon, name: component.name, title});
            }

            if (component.connection?.authorizationRequired) {
                requiredConnections.set(component.name, {componentName: component.name, title});
            }
        });

    return {
        apps: [...appsByName.values()],
        categoryIds: template.categories,
        categoryLabels: template.categories.map(getTemplateCategoryLabel),
        description: template.description || template.project?.description,
        featured: template.featured,
        id: template.id!,
        name: template.project?.name ?? '',
        requiredConnections: [...requiredConnections.values()],
        workflowCount: template.workflows.length,
        workflowLabels: template.workflows.map((workflow) => workflow.label),
    };
};

const normalize = (text: string) =>
    text
        .toLowerCase()
        .replace(/[^\p{L}\p{N}]+/gu, ' ')
        .trim();

/**
 * Matches at the start of a word in the template's name, description, categories or apps, so "ai" finds the AI
 * category and not every "Gmail".
 */
export const matchesTemplateQuery = (template: SearchableTemplateI, query?: string) => {
    const needle = normalize(query ?? '');

    if (!needle) {
        return true;
    }

    return [
        template.name,
        template.description ?? '',
        ...template.categoryLabels,
        ...template.apps.map((app) => app.title),
    ].some((field) => ` ${normalize(field)}`.includes(` ${needle}`));
};

/**
 * Categories from the catalog itself, counted within the current search. "Getting started" leads, the rest follow
 * alphabetically so the list doesn't reshuffle as the catalog grows.
 */
export const getGalleryCategories = (
    templates: CategorizedTemplateType[],
    searchMatches: CategorizedTemplateType[]
): GalleryCategoryI[] => {
    const labels = new Map<string, string>();

    templates.forEach((template) =>
        template.categoryIds.forEach((categoryId, index) => labels.set(categoryId, template.categoryLabels[index]))
    );

    return [...labels.entries()]
        .map(([id, label]) => ({
            count: searchMatches.filter((template) => template.categoryIds.includes(id)).length,
            id,
            label,
        }))
        .sort((first, second) => {
            if (first.id === GETTING_STARTED_CATEGORY_ID || second.id === GETTING_STARTED_CATEGORY_ID) {
                return first.id === GETTING_STARTED_CATEGORY_ID ? -1 : 1;
            }

            return first.label.localeCompare(second.label);
        });
};
