import {AutomationProjectCategoriesQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type AutomationProjectCategoryType = AutomationProjectCategoriesQuery['automationProjectCategories'][number];

export interface AutomationProjectListEntryI {
    category?: {id?: number; name?: string};
    description?: string;
    id: string;
    lastModifiedDate?: Date;
    lastPublishedDate?: Date;
    name: string;
    project: AutomationProjectType;
    unpublishedChanges: boolean;
}

const getLatestTemplateModifiedDate = (project: AutomationProjectType) =>
    project.workflowTemplates.reduce<Date | undefined>((latestDate, workflowTemplate) => {
        if (!workflowTemplate.lastModifiedDate) {
            return latestDate;
        }

        const modifiedDate = new Date(workflowTemplate.lastModifiedDate);

        return !latestDate || modifiedDate > latestDate ? modifiedDate : latestDate;
    }, undefined);

export function toAutomationProjectListEntries(
    projects: AutomationProjectType[],
    categories: AutomationProjectCategoryType[] = []
): AutomationProjectListEntryI[] {
    const categoryNamesById = new Map(categories.map((category) => [category.id, category.name]));

    return projects.map((project) => ({
        category: project.categoryId
            ? {id: Number(project.categoryId), name: categoryNamesById.get(project.categoryId)}
            : undefined,
        description: project.description ?? undefined,
        id: project.id,
        lastModifiedDate: getLatestTemplateModifiedDate(project),
        lastPublishedDate: project.lastPublishedDate ? new Date(project.lastPublishedDate) : undefined,
        name: project.name,
        project,
        unpublishedChanges: project.unpublishedChanges,
    }));
}
