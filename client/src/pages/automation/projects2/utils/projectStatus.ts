import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {Project} from '@/shared/middleware/automation/configuration';

export type ProjectStatusFilterType = 'all' | 'neverPublished' | 'published' | 'unpublishedChanges';

export type ProjectPublishStateType = Exclude<ProjectStatusFilterType, 'all'>;

export type ProjectSortKeyType = 'modified' | 'name' | 'published';

export const PROJECT_STATUS_FILTERS: ProjectStatusFilterType[] = [
    'all',
    'unpublishedChanges',
    'published',
    'neverPublished',
];

export const PROJECT_STATUS_FILTER_LABELS: Record<ProjectStatusFilterType, string> = {
    all: 'All',
    neverPublished: 'Never published',
    published: 'Published',
    unpublishedChanges: 'Unpublished changes',
};

export const EMPTY_PROJECT_STATUS_FILTER_MESSAGES: Record<ProjectStatusFilterType, string> = {
    all: 'No projects to show.',
    neverPublished: 'Every project has been published.',
    published: 'No project is published without changes.',
    unpublishedChanges: 'No published project has changes waiting.',
};

export const PROJECT_SORT_KEYS: ProjectSortKeyType[] = ['name', 'modified', 'published'];

export const PROJECT_SORT_KEY_LABELS: Record<ProjectSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
    published: 'Published',
};

export const DEFAULT_PROJECT_SORT_DIRECTIONS: Record<ProjectSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
    published: 'desc',
};

export const DEFAULT_PROJECT_SORT: ListSortI<ProjectSortKeyType> = {direction: 'asc', key: 'name'};

export const getProjectSortDirectionLabel = (key: ProjectSortKeyType, direction: SortDirectionType) => {
    if (key === 'name') {
        return direction === 'asc' ? 'A to Z' : 'Z to A';
    }

    return direction === 'desc' ? 'Newest first' : 'Oldest first';
};

type ProjectPublishSourceType = Pick<Project, 'lastPublishedDate' | 'unpublishedChanges'>;

export function getProjectPublishState(project: ProjectPublishSourceType): ProjectPublishStateType {
    if (!project.lastPublishedDate) {
        return 'neverPublished';
    }

    return project.unpublishedChanges ? 'unpublishedChanges' : 'published';
}

export function matchesProjectStatusFilter(
    project: ProjectPublishSourceType,
    statusFilter: ProjectStatusFilterType
): boolean {
    return statusFilter === 'all' || getProjectPublishState(project) === statusFilter;
}

export function countProjectsByStatusFilter(
    projects: ProjectPublishSourceType[]
): Record<ProjectStatusFilterType, number> {
    const counts: Record<ProjectStatusFilterType, number> = {
        all: projects.length,
        neverPublished: 0,
        published: 0,
        unpublishedChanges: 0,
    };

    projects.forEach((project) => {
        counts[getProjectPublishState(project)] += 1;
    });

    return counts;
}

interface SearchableProjectI {
    description?: string;
    name?: string;
}

export function matchesProjectSearch(project: SearchableProjectI, searchText: string): boolean {
    const normalizedSearchText = searchText.trim().toLowerCase();

    if (!normalizedSearchText) {
        return true;
    }

    return (
        (project.name ?? '').toLowerCase().includes(normalizedSearchText) ||
        !!project.description?.toLowerCase().includes(normalizedSearchText)
    );
}

interface SortableProjectI {
    lastModifiedDate?: Date;
    lastPublishedDate?: Date;
    name?: string;
}

export function sortProjects<ProjectType extends SortableProjectI>(
    projects: ProjectType[],
    sort: ListSortI<ProjectSortKeyType>
): ProjectType[] {
    const compareNames = (first: ProjectType, second: ProjectType) =>
        nameCollator.compare(first.name ?? '', second.name ?? '');

    const compare = (first: ProjectType, second: ProjectType): number => {
        switch (sort.key) {
            case 'modified':
                return (
                    compareOptionalDates(first.lastModifiedDate, second.lastModifiedDate, sort.direction) ||
                    compareNames(first, second)
                );
            case 'published':
                return (
                    compareOptionalDates(first.lastPublishedDate, second.lastPublishedDate, sort.direction) ||
                    compareNames(first, second)
                );
            default:
                return (sort.direction === 'asc' ? 1 : -1) * compareNames(first, second);
        }
    };

    return [...projects].sort(compare);
}

export const UNCATEGORIZED_LABEL = 'No category';

export interface ProjectCategoryGroupI<ProjectType> {
    categoryId?: number;
    categoryName: string;
    projects: ProjectType[];
}

interface CategorizedProjectI {
    category?: {id?: number; name?: string};
}

export function groupProjectsByCategory<ProjectType extends CategorizedProjectI>(
    projects: ProjectType[]
): ProjectCategoryGroupI<ProjectType>[] {
    const groups = new Map<number | undefined, ProjectCategoryGroupI<ProjectType>>();

    projects.forEach((project) => {
        const categoryId = project.category?.id;
        const group = groups.get(categoryId);

        if (group) {
            group.projects.push(project);
        } else {
            groups.set(categoryId, {
                categoryId,
                categoryName: project.category?.name ?? UNCATEGORIZED_LABEL,
                projects: [project],
            });
        }
    });

    return [...groups.values()].sort((first, second) => {
        if (first.categoryId === undefined || second.categoryId === undefined) {
            return Number(first.categoryId === undefined) - Number(second.categoryId === undefined);
        }

        return nameCollator.compare(first.categoryName, second.categoryName);
    });
}
