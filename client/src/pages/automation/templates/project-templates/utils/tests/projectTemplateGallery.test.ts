import {describe, expect, it} from 'vitest';

import {
    GalleryProjectTemplateI,
    getGalleryCategories,
    matchesTemplateQuery,
    toGalleryProjectTemplate,
} from '../projectTemplateGallery';

import type {PreBuiltProjectTemplatesQuery} from '@/shared/middleware/graphql';

type PreBuiltProjectTemplateType = PreBuiltProjectTemplatesQuery['preBuiltProjectTemplates'][number];

const component = (name: string, title: string, authorizationRequired?: boolean) => ({
    connection: authorizationRequired === undefined ? null : {authorizationRequired, componentName: name, version: 1},
    icon: `${name}.svg`,
    name,
    title,
    version: 1,
});

const preBuiltTemplate = (overrides: Partial<PreBuiltProjectTemplateType> = {}): PreBuiltProjectTemplateType => ({
    authorName: null,
    categories: ['getting-started'],
    components: [
        {key: 'workflow-1', value: [component('httpClient', 'HTTP Client', false), component('logger', 'Logger')]},
        {key: 'workflow-2', value: [component('logger', 'Logger'), component('slack', 'Slack', true), null]},
    ],
    description: 'Learn ByteChef one workflow at a time.',
    featured: true,
    id: 'template-1',
    project: {description: 'Project description', name: 'Getting started'},
    projectVersion: 1,
    publicUrl: null,
    workflows: [
        {id: 'workflow-1', label: 'First'},
        {id: 'workflow-2', label: 'Second'},
    ],
    ...overrides,
});

const galleryTemplate = (overrides: Partial<GalleryProjectTemplateI> = {}): GalleryProjectTemplateI => ({
    apps: [],
    categoryIds: [],
    categoryLabels: [],
    description: null,
    featured: false,
    id: 'template',
    name: 'Template',
    requiredConnections: [],
    workflowCount: 1,
    workflowLabels: [],
    ...overrides,
});

describe('toGalleryProjectTemplate', () => {
    it('lists every app once across the workflows', () => {
        const template = toGalleryProjectTemplate(preBuiltTemplate());

        expect(template.apps.map((app) => app.title)).toEqual(['HTTP Client', 'Logger', 'Slack']);
    });

    it('lists only connections a component requires', () => {
        const template = toGalleryProjectTemplate(preBuiltTemplate());

        expect(template.requiredConnections).toEqual([{componentName: 'slack', title: 'Slack'}]);
    });

    it('labels categories and counts workflows', () => {
        const template = toGalleryProjectTemplate(preBuiltTemplate({categories: ['getting-started', 'ai']}));

        expect(template.categoryLabels).toEqual(['Getting started', 'AI']);
        expect(template.workflowCount).toBe(2);
        expect(template.name).toBe('Getting started');
        expect(template.workflowLabels).toEqual(['First', 'Second']);
        expect(template.featured).toBe(true);
    });

    it('prefers the template description and falls back to the project description', () => {
        expect(toGalleryProjectTemplate(preBuiltTemplate()).description).toBe('Learn ByteChef one workflow at a time.');
        expect(toGalleryProjectTemplate(preBuiltTemplate({description: null})).description).toBe('Project description');
    });
});

describe('matchesTemplateQuery', () => {
    const template = galleryTemplate({
        apps: [{name: 'googleMail', title: 'Gmail'}],
        categoryLabels: ['AI'],
        description: 'Summarize new tickets',
        name: 'Support triage',
    });

    it('matches everything when there is no query', () => {
        expect(matchesTemplateQuery(template, '')).toBe(true);
        expect(matchesTemplateQuery(template, undefined)).toBe(true);
    });

    it('matches the start of a word in the name, description, categories and apps', () => {
        expect(matchesTemplateQuery(template, 'triage')).toBe(true);
        expect(matchesTemplateQuery(template, 'TICK')).toBe(true);
        expect(matchesTemplateQuery(template, 'ai')).toBe(true);
        expect(matchesTemplateQuery(template, 'gmail')).toBe(true);
    });

    it('does not match inside a word', () => {
        expect(matchesTemplateQuery(galleryTemplate({apps: [{name: 'googleMail', title: 'Gmail'}]}), 'ai')).toBe(false);
    });
});

describe('getGalleryCategories', () => {
    const templates = [
        galleryTemplate({categoryIds: ['support', 'ai'], categoryLabels: ['Support', 'AI'], id: 'triage'}),
        galleryTemplate({categoryIds: ['ai'], categoryLabels: ['AI'], id: 'research'}),
        galleryTemplate({categoryIds: ['getting-started'], categoryLabels: ['Getting started'], id: 'intro'}),
    ];

    it('puts Getting started first, then sorts by name, with overlapping counts', () => {
        expect(getGalleryCategories(templates, templates)).toEqual([
            {count: 1, id: 'getting-started', label: 'Getting started'},
            {count: 2, id: 'ai', label: 'AI'},
            {count: 1, id: 'support', label: 'Support'},
        ]);
    });

    it('counts only the templates that match the search, and keeps empty categories', () => {
        expect(getGalleryCategories(templates, [templates[1]]).map((category) => category.count)).toEqual([0, 1, 0]);
    });
});
