import {useOrganizationTemplates} from '@/ee/pages/automation/templates/hooks/useOrganizationTemplates';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const ORGANIZATION_TEMPLATES = [
    {categories: ['sales'], description: 'Collects new leads', name: 'Intake', uuid: 'uuid-1'},
    {categories: ['finance'], description: 'Checks an invoice', name: 'Lead cost', uuid: 'uuid-2'},
    {categories: ['finance'], description: 'Sends reminders', name: 'Dunning', uuid: 'uuid-3'},
];

const fetchMock = vi.fn();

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
        fetchMock.mockResolvedValue({
            json: () => Promise.resolve({data: {organizationTemplates: ORGANIZATION_TEMPLATES}}),
            ok: true,
        });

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

    it('filters by name, description and category with a single request', async () => {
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
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });
});
