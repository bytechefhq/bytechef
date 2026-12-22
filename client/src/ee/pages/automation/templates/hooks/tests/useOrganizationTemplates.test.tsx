import {useOrganizationTemplates} from '@/ee/pages/automation/templates/hooks/useOrganizationTemplates';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const ORGANIZATION_TEMPLATES = [
    {
        categories: ['sales'],
        componentNames: ['googleMail', 'slack'],
        description: 'Collects new leads',
        name: 'Intake',
        uuid: 'uuid-1',
    },
    {
        categories: ['finance'],
        componentNames: ['googleSheets'],
        description: 'Checks an invoice',
        name: 'Lead cost',
        uuid: 'uuid-2',
    },
    {categories: ['finance'], componentNames: [], description: 'Sends reminders', name: 'Dunning', uuid: 'uuid-3'},
];

const COMPONENT_DEFINITIONS = [
    {name: 'googleMail', title: 'Gmail', version: 1},
    {name: 'googleSheets', title: 'Google Sheets', version: 1},
    {name: 'slack', title: 'Slack', version: 1},
];

let componentDefinitionsAvailable: boolean;

const fetchMock = vi.fn();

const getRequestedUrls = (path: string) =>
    fetchMock.mock.calls.map(([url]) => String(url)).filter((url) => url.includes(path));

const renderOrganizationTemplates = () => {
    const queryClient = new QueryClient();

    return renderHook(
        (props: {category?: string; query?: string}) =>
            useOrganizationTemplates({
                ...props,
                type: OrganizationTemplateType.Project,
            }),
        {
            initialProps: {},
            wrapper: ({children}: {children: ReactNode}) => (
                <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
            ),
        }
    );
};

describe('useOrganizationTemplates', () => {
    beforeEach(() => {
        fetchMock.mockReset();
        fetchMock.mockImplementation(async (url: string) => {
            if (!url.includes('/component-definitions')) {
                return {json: async () => ({data: {organizationTemplates: ORGANIZATION_TEMPLATES}}), ok: true};
            }

            return componentDefinitionsAvailable
                ? {json: async () => COMPONENT_DEFINITIONS, ok: true, status: 200}
                : new Promise(() => {});
        });

        componentDefinitionsAvailable = true;

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('sends no request in CE and is not loading', () => {
        applicationInfoStore.setState({application: {edition: EditionType.CE}});

        const {result} = renderOrganizationTemplates();

        expect(fetchMock).not.toHaveBeenCalled();
        expect(result.current.isEnterpriseEdition).toBe(false);
        expect(result.current.isLoading).toBe(false);
        expect(result.current.allOrganizationTemplates).toEqual([]);
    });

    it('filters by name, description and category', async () => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        const {rerender, result} = renderOrganizationTemplates();

        expect(result.current.isLoading).toBe(true);

        await waitFor(() => {
            expect(result.current.organizationTemplates).toHaveLength(3);
        });

        rerender({category: 'finance', query: 'LEAD'});

        expect(result.current.searchMatches.map(({name}) => name)).toEqual(['Intake', 'Lead cost']);
        expect(result.current.organizationTemplates.map(({name}) => name)).toEqual(['Lead cost']);
        expect(result.current.allOrganizationTemplates).toHaveLength(3);

        rerender({query: '  '});

        expect(result.current.organizationTemplates).toHaveLength(3);
        expect(getRequestedUrls('/graphql')).toHaveLength(1);
    });

    it.each([
        ['  Gmail ', ['Intake']],
        ['SLACK', ['Intake']],
        ['google sheets', ['Lead cost']],
        ['sheets', ['Lead cost']],
        ['Finance', ['Lead cost', 'Dunning']],
        [' new leads ', ['Intake']],
        ['mail', []],
        ['voice', []],
    ])('finds templates by the start of a word for "%s"', async (query, names) => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        const {rerender, result} = renderOrganizationTemplates();

        await waitFor(() => {
            expect(result.current.organizationTemplates).toHaveLength(3);
        });

        rerender({query});

        await waitFor(() => {
            expect(result.current.searchMatches.map(({name}) => name)).toEqual(names);
        });

        expect(getRequestedUrls('/component-definitions')).toHaveLength(1);
    });

    it('finds templates by the component names while the titles are not loaded', async () => {
        componentDefinitionsAvailable = false;

        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        const {rerender, result} = renderOrganizationTemplates();

        await waitFor(() => {
            expect(result.current.organizationTemplates).toHaveLength(3);
        });

        rerender({query: 'google sheets'});

        expect(result.current.searchMatches.map(({name}) => name)).toEqual(['Lead cost']);

        rerender({query: 'slack'});

        expect(result.current.searchMatches.map(({name}) => name)).toEqual(['Intake']);
    });
});
