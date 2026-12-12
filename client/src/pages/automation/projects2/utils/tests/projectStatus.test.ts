import {Project} from '@/shared/middleware/automation/configuration';
import {describe, expect, it} from 'vitest';

import {
    PROJECT_STATUS_FILTERS,
    countProjectsByStatusFilter,
    getProjectPublishState,
    groupProjectsByCategory,
    matchesProjectSearch,
    matchesProjectStatusFilter,
    sortProjects,
} from '../projectStatus';

const project = (overrides: Record<string, unknown>) =>
    ({
        category: undefined,
        description: undefined,
        id: 1,
        lastModifiedDate: undefined,
        lastPublishedDate: undefined,
        name: 'Project',
        unpublishedChanges: false,
        ...overrides,
    }) as Project;

describe('getProjectPublishState', () => {
    it('calls a project without a publish date never published, whatever unpublishedChanges says', () => {
        expect(getProjectPublishState({lastPublishedDate: undefined, unpublishedChanges: true})).toBe('neverPublished');
    });

    it('separates a published project with changes from one without', () => {
        const publishedDate = new Date('2026-01-01');

        expect(getProjectPublishState({lastPublishedDate: publishedDate, unpublishedChanges: true})).toBe(
            'unpublishedChanges'
        );
        expect(getProjectPublishState({lastPublishedDate: publishedDate, unpublishedChanges: false})).toBe('published');
    });
});

describe('status filters', () => {
    const projects = [
        project({id: 1, lastPublishedDate: new Date('2026-01-01'), unpublishedChanges: true}),
        project({id: 2, lastPublishedDate: new Date('2026-01-01'), unpublishedChanges: true}),
        project({id: 3, lastPublishedDate: new Date('2026-01-01')}),
        project({id: 4, unpublishedChanges: true}),
    ];

    it('lists the chips in order', () => {
        expect(PROJECT_STATUS_FILTERS).toEqual(['all', 'unpublishedChanges', 'published', 'neverPublished']);
    });

    it('counts every project in exactly one filter besides all', () => {
        expect(countProjectsByStatusFilter(projects)).toEqual({
            all: 4,
            neverPublished: 1,
            published: 1,
            unpublishedChanges: 2,
        });

        projects.forEach((listedProject) => {
            const matchingFilters = PROJECT_STATUS_FILTERS.filter(
                (filter) => filter !== 'all' && matchesProjectStatusFilter(listedProject, filter)
            );

            expect(matchingFilters).toHaveLength(1);
        });
    });
});

describe('matchesProjectSearch', () => {
    it('matches the name or the description, ignoring case', () => {
        const searchedProject = project({description: 'Sends the weekly REPORT', name: 'Digest'});

        expect(matchesProjectSearch(searchedProject, 'dig')).toBe(true);
        expect(matchesProjectSearch(searchedProject, 'report')).toBe(true);
        expect(matchesProjectSearch(searchedProject, 'invoice')).toBe(false);
        expect(matchesProjectSearch(searchedProject, '  ')).toBe(true);
    });
});

describe('sortProjects', () => {
    it('keeps never-published projects last when sorting by publish date, newest first', () => {
        const sortedProjects = sortProjects(
            [
                project({id: 1, name: 'Draft'}),
                project({id: 2, lastPublishedDate: new Date('2026-01-01'), name: 'Old'}),
                project({id: 3, lastPublishedDate: new Date('2026-03-01'), name: 'New'}),
            ],
            {direction: 'desc', key: 'published'}
        );

        expect(sortedProjects.map((sortedProject) => sortedProject.name)).toEqual(['New', 'Old', 'Draft']);
    });

    it('sorts names naturally and breaks date ties by name', () => {
        const sameDate = new Date('2026-02-01');

        expect(
            sortProjects(
                [
                    project({lastModifiedDate: sameDate, name: 'Project 10'}),
                    project({lastModifiedDate: sameDate, name: 'Project 2'}),
                ],
                {direction: 'desc', key: 'modified'}
            ).map((sortedProject) => sortedProject.name)
        ).toEqual(['Project 2', 'Project 10']);
    });
});

describe('groupProjectsByCategory', () => {
    it('orders categories A to Z with uncategorized projects last', () => {
        const groups = groupProjectsByCategory([
            project({category: {id: 2, name: 'Sales'}, id: 1}),
            project({id: 2}),
            project({category: {id: 1, name: 'Marketing'}, id: 3}),
            project({category: {id: 2, name: 'Sales'}, id: 4}),
        ]);

        expect(groups.map((group) => [group.categoryName, group.projects.map((member) => member.id)])).toEqual([
            ['Marketing', [3]],
            ['Sales', [1, 4]],
            ['No category', [2]],
        ]);
    });
});
