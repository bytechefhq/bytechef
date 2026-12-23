import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowTemplates from '../WorkflowTemplates';

import type {OrganizationTemplatesQuery, PreBuiltWorkflowTemplatesQuery} from '@/shared/middleware/graphql';

type OrganizationTemplateItemType = OrganizationTemplatesQuery['organizationTemplates'][number];
type WorkflowTemplateType = PreBuiltWorkflowTemplatesQuery['preBuiltWorkflowTemplates'][number];
type WorkflowTemplateComponentType = WorkflowTemplateType['components'][number];

const hoisted = vi.hoisted(() => ({
    error: null as Error | null,
    hasData: true,
    isFetching: false,
    isLoading: false,
    organizationTemplates: [] as Array<unknown>,
    organizationTemplatesError: false,
    organizationTemplatesLoading: false,
    refetch: vi.fn(),
    refetchOrganizationTemplates: vi.fn(),
    templates: [] as Array<unknown>,
    useOrganizationTemplatesQuery: vi.fn(),
    usePreBuiltWorkflowTemplatesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useOrganizationTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        const enabled = options?.enabled !== false;

        if (enabled) {
            hoisted.useOrganizationTemplatesQuery(variables);
        }

        const pending = !enabled || hoisted.organizationTemplatesLoading;

        return {
            data:
                pending || hoisted.organizationTemplatesError
                    ? undefined
                    : {organizationTemplates: hoisted.organizationTemplates},
            isError: enabled && hoisted.organizationTemplatesError,
            isPending: pending,
            refetch: hoisted.refetchOrganizationTemplates,
        };
    },
    usePreBuiltWorkflowTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.usePreBuiltWorkflowTemplatesQuery(variables, options);

        const enabled = options?.enabled !== false;

        return {
            data: enabled && hoisted.hasData ? {preBuiltWorkflowTemplates: hoisted.templates} : undefined,
            error: hoisted.error,
            isError: hoisted.error != null,
            isFetching: hoisted.isFetching,
            isLoading: enabled && hoisted.isLoading,
            refetch: hoisted.refetch,
        };
    },
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: []}),
}));

vi.mock('@/pages/automation/templates/components/TemplateCard', () => ({
    TemplateCard: ({icons, title}: {icons: Array<string>; title: string}) => (
        <div data-icons={icons.join('|')} data-testid="template-card">
            {title}
        </div>
    ),
}));

const makeComponent = (icon: string | null): WorkflowTemplateComponentType => ({
    connection: null,
    icon,
    name: 'component',
    title: 'Component',
    version: 1,
});

const makeTemplate = (overrides: Partial<WorkflowTemplateType> = {}): WorkflowTemplateType => ({
    authorName: 'ByteChef',
    categories: [],
    components: [],
    description: null,
    id: 'template-1',
    projectVersion: 1,
    publicUrl: null,
    workflow: {description: 'Alpha description', label: 'Alpha Workflow'},
    ...overrides,
});

const makeOrganizationTemplate = (name: string, categories: string[] = ['sales']): OrganizationTemplateItemType => ({
    categories,
    componentNames: [],
    createdBy: null,
    description: `${name} description`,
    lastModifiedDate: 1766361600000,
    name,
    republishable: true,
    snapshotDate: 1766361600000,
    sourceLastPublishedVersion: 1,
    sourceProjectId: '1',
    sourceProjectName: 'Source',
    sourceProjectVersion: 1,
    sourceWorkflowUuid: null,
    sourceWorkspaceId: '7',
    sourceWorkspaceName: 'Marketing Ops',
    type: OrganizationTemplateType.Workflow,
    uuid: `${name.toLowerCase().replace(/ /g, '-')}-uuid`,
    workflowCount: 1,
});

const renderWorkflowTemplates = (initialEntry = '/') =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <WorkflowTemplates />
        </MemoryRouter>
    );

describe('WorkflowTemplates', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        applicationInfoStore.setState({application: {edition: EditionType.CE}, workflowTemplates: {enabled: true}});

        hoisted.error = null;
        hoisted.hasData = true;
        hoisted.isFetching = false;
        hoisted.isLoading = false;
        hoisted.organizationTemplates = [];
        hoisted.organizationTemplatesError = false;
        hoisted.organizationTemplatesLoading = false;
        hoisted.templates = [];
    });

    it('renders skeletons instead of an empty state while loading', () => {
        hoisted.isLoading = true;

        const {container} = renderWorkflowTemplates();

        expect(container.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(3);
        expect(screen.queryByText('No workflow templates')).not.toBeInTheDocument();
    });

    it('renders a card for every template', () => {
        hoisted.templates = [
            makeTemplate({id: 'template-1', workflow: {description: null, label: 'Alpha Workflow'}}),
            makeTemplate({id: 'template-2', workflow: {description: null, label: 'Beta Workflow'}}),
        ];

        renderWorkflowTemplates();

        expect(screen.getAllByTestId('template-card')).toHaveLength(2);
        expect(screen.getByText('Alpha Workflow')).toBeInTheDocument();
        expect(screen.getByText('Beta Workflow')).toBeInTheDocument();
        expect(screen.queryByText('No workflow templates')).not.toBeInTheDocument();
    });

    it('passes only non-null icons to the card', () => {
        hoisted.templates = [
            makeTemplate({
                components: [makeComponent('alpha.svg'), makeComponent(null), makeComponent('beta.svg')],
            }),
        ];

        renderWorkflowTemplates();

        expect(screen.getByTestId('template-card')).toHaveAttribute('data-icons', 'alpha.svg|beta.svg');
    });

    it('says there is nothing to import when no template is returned', () => {
        renderWorkflowTemplates();

        expect(screen.getByText('No workflow templates')).toBeInTheDocument();
        expect(screen.getByText('There are no workflow templates available to import yet.')).toBeInTheDocument();
    });

    it('shows the empty state when the query resolves without data', () => {
        hoisted.hasData = false;

        renderWorkflowTemplates();

        expect(screen.getByText('No workflow templates')).toBeInTheDocument();
    });

    it.each(['/', '/?q=nothing'])('offers a retry when the templates fail to load at %s', async (initialEntry) => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.hasData = false;

        renderWorkflowTemplates(initialEntry);

        expect(screen.getByText("Couldn't load workflow templates")).toBeInTheDocument();
        expect(screen.getByText('Failed to fetch. Check your connection and try again.')).toBeInTheDocument();
        expect(screen.queryByText(/^No /)).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(hoisted.refetch).toHaveBeenCalledTimes(1);
    });

    it('shows only the message of a server error', () => {
        hoisted.error = new GraphQLResponseError('Access is denied');
        hoisted.hasData = false;

        renderWorkflowTemplates();

        expect(screen.getByText('Access is denied')).toBeInTheDocument();
        expect(screen.queryByText(/Check your connection/)).not.toBeInTheDocument();
    });

    it('shows the retry in progress', () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.hasData = false;
        hoisted.isFetching = true;

        renderWorkflowTemplates();

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    it('keeps the loaded templates when a background refetch fails', () => {
        hoisted.error = new Error('Failed to fetch');
        hoisted.templates = [makeTemplate()];

        renderWorkflowTemplates();

        expect(screen.getByText('Alpha Workflow')).toBeInTheDocument();
        expect(screen.queryByText("Couldn't load workflow templates")).not.toBeInTheDocument();
    });

    it('says nothing matched when a search query is active', () => {
        renderWorkflowTemplates('/?q=nothing+matches+this');

        expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
        expect(screen.getByText('Try a different search term or category.')).toBeInTheDocument();
    });

    it('says nothing matched when a category is selected', () => {
        renderWorkflowTemplates('/?category=marketing');

        expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
    });

    it('sends no organization template query in CE', () => {
        renderWorkflowTemplates('/?q=lead');

        expect(hoisted.useOrganizationTemplatesQuery).not.toHaveBeenCalled();
        expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
    });

    it('neither loads nor shows the public catalog when it is turned off', () => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}, workflowTemplates: {enabled: false}});

        hoisted.isLoading = true;

        renderWorkflowTemplates();

        expect(hoisted.usePreBuiltWorkflowTemplatesQuery).not.toHaveBeenCalledWith(
            expect.anything(),
            expect.not.objectContaining({enabled: false})
        );
        expect(screen.getByText('No templates published for your organization yet')).toBeInTheDocument();
        expect(screen.queryByText('No workflow templates')).not.toBeInTheDocument();
        expect(document.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(0);
    });

    describe('with organization templates', () => {
        beforeEach(() => {
            applicationInfoStore.setState({application: {edition: EditionType.EE}});
        });

        it('shows only the organization template a search matches, without a public message', () => {
            hoisted.organizationTemplates = [
                makeOrganizationTemplate('Lead intake'),
                makeOrganizationTemplate('Invoice check'),
            ];

            renderWorkflowTemplates('/?q=lead');

            expect(screen.getByText('Lead intake')).toBeInTheDocument();
            expect(screen.queryByText('Invoice check')).not.toBeInTheDocument();
            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
        });

        it('filters the organization templates by the category in the URL', () => {
            hoisted.organizationTemplates = [
                makeOrganizationTemplate('Lead intake'),
                makeOrganizationTemplate('Invoice check', ['finance']),
            ];

            renderWorkflowTemplates('/?category=finance');

            expect(screen.getByText('Invoice check')).toBeInTheDocument();
            expect(screen.queryByText('Lead intake')).not.toBeInTheDocument();
        });

        it('shows no public message for an empty catalog', () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderWorkflowTemplates();

            expect(screen.getByText('Lead intake')).toBeInTheDocument();
            expect(screen.queryByText('No workflow templates')).not.toBeInTheDocument();
        });

        it('shows one message when nothing matches anywhere', () => {
            hoisted.organizationTemplates = [makeOrganizationTemplate('Lead intake')];

            renderWorkflowTemplates('/?q=nothing');

            expect(screen.getAllByText(/^No /)).toHaveLength(1);
            expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
        });

        it.each([
            {isLoading: false, organizationTemplatesLoading: true},
            {isLoading: true, organizationTemplatesLoading: false},
        ])('claims nothing while a list is loading: $isLoading, $organizationTemplatesLoading', (loading) => {
            Object.assign(hoisted, loading);

            renderWorkflowTemplates('/?q=lead');

            expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
            expect(document.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(3);
        });

        it.each(['/', '/?q=nothing'])(
            'shows the load failure of the organization templates and claims nothing at %s',
            (initialEntry) => {
                hoisted.organizationTemplatesError = true;

                renderWorkflowTemplates(initialEntry);

                expect(screen.getByRole('heading', {name: 'Your organization'})).toBeInTheDocument();
                expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
                expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
            }
        );

        it.each([
            {initialEntry: '/', organizationTemplates: [makeOrganizationTemplate('Lead intake')]},
            {initialEntry: '/?q=nothing', organizationTemplates: [makeOrganizationTemplate('Lead intake')]},
            {initialEntry: '/', organizationTemplates: []},
        ])(
            'shows the load failure of the public templates and claims nothing at $initialEntry',
            ({initialEntry, organizationTemplates}) => {
                hoisted.error = new Error('Failed to fetch');
                hoisted.hasData = false;
                hoisted.organizationTemplates = organizationTemplates;

                renderWorkflowTemplates(initialEntry);

                expect(screen.queryAllByText('Lead intake')).toHaveLength(
                    initialEntry === '/' ? organizationTemplates.length : 0
                );
                expect(screen.getByText("Couldn't load workflow templates")).toBeInTheDocument();
                expect(screen.queryByText(/^No /)).not.toBeInTheDocument();
            }
        );

        it('reloads only the organization templates from their section', async () => {
            hoisted.organizationTemplatesError = true;

            renderWorkflowTemplates();

            const section = screen.getByRole('region', {name: 'Your organization'});

            await userEvent.click(within(section).getByRole('button', {name: 'Try again'}));

            expect(hoisted.refetchOrganizationTemplates).toHaveBeenCalledTimes(1);
            expect(hoisted.refetch).not.toHaveBeenCalled();
        });

        it('keeps the public templates when the organization templates fail to load', () => {
            hoisted.organizationTemplatesError = true;
            hoisted.templates = [makeTemplate()];

            renderWorkflowTemplates();

            expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
            expect(screen.getByText('Alpha Workflow')).toBeInTheDocument();
        });
    });
});
