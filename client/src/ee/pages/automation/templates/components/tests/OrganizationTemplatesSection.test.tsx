import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import OrganizationTemplatesSection from '@/ee/pages/automation/templates/components/OrganizationTemplatesSection';
import {OrganizationTemplateType, OrganizationTemplatesQuery} from '@/shared/middleware/graphql';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

type OrganizationTemplateItemType = OrganizationTemplatesQuery['organizationTemplates'][number];

const hoisted = vi.hoisted(() => ({
    isError: false,
    isLoading: false,
    templates: [] as Array<unknown>,
    useOrganizationTemplatesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useOrganizationTemplatesQuery: (variables: unknown) => {
        hoisted.useOrganizationTemplatesQuery(variables);

        return {
            data: hoisted.isLoading || hoisted.isError ? undefined : {organizationTemplates: hoisted.templates},
            isError: hoisted.isError,
            isLoading: hoisted.isLoading,
        };
    },
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({
        data: [
            {icon: 'slack.svg', name: 'slack', title: 'Slack'},
            {name: 'iconless', title: 'Iconless'},
        ],
    }),
}));

vi.mock('@/components/LazyLoadSVG/LazyLoadSVG', () => ({
    default: ({src}: {src: string}) => <span data-testid="icon">{src}</span>,
}));

const makeTemplate = (overrides: Partial<OrganizationTemplateItemType> = {}): OrganizationTemplateItemType => ({
    categories: ['sales'],
    componentNames: [],
    createdBy: 'admin@localhost.com',
    description: 'Template description',
    lastModifiedDate: 1766361600000,
    name: 'Lead intake',
    republishable: true,
    snapshotDate: 1766361600000,
    sourceLastPublishedVersion: 1,
    sourceProjectId: '1',
    sourceProjectName: 'Leads',
    sourceProjectVersion: 1,
    sourceWorkflowUuid: null,
    sourceWorkspaceId: '7',
    sourceWorkspaceName: 'Marketing Ops',
    type: OrganizationTemplateType.Project,
    uuid: 'uuid-1',
    workflowCount: 1,
    ...overrides,
});

const renderSection = ({
    category = '',
    query = '',
    type = OrganizationTemplateType.Project,
    url = '/automation/projects/templates',
} = {}) => {
    const section = <OrganizationTemplatesSection category={category} query={query} type={type} />;

    return render(
        <MemoryRouter initialEntries={[url]}>
            <TooltipProvider>
                <Routes>
                    <Route element={section} path="/automation/projects/templates" />

                    <Route element={section} path="/automation/projects/:projectId/templates" />
                </Routes>
            </TooltipProvider>
        </MemoryRouter>
    );
};

describe('OrganizationTemplatesSection', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.isError = false;
        hoisted.isLoading = false;
        hoisted.templates = [];

        applicationInfoStore.setState({application: {edition: EditionType.EE}, workflowTemplates: {enabled: true}});
    });

    it('shows a heading and a linked card for every template', () => {
        hoisted.templates = [makeTemplate(), makeTemplate({name: 'Lead scoring', uuid: 'uuid-2'})];

        renderSection();

        expect(screen.getByRole('heading', {name: 'Your organization'})).toBeInTheDocument();
        expect(screen.getAllByRole('link')).toHaveLength(2);
        expect(screen.getByRole('link', {name: /Lead intake/})).toHaveAttribute(
            'href',
            '/automation/projects/templates/organization/uuid-1'
        );
        expect(screen.getByRole('link', {name: /Lead scoring/})).toHaveAttribute(
            'href',
            '/automation/projects/templates/organization/uuid-2'
        );
    });

    it('links a workflow template below the project it was opened from', () => {
        hoisted.templates = [makeTemplate({type: OrganizationTemplateType.Workflow})];

        renderSection({type: OrganizationTemplateType.Workflow, url: '/automation/projects/3/templates'});

        expect(screen.getByRole('link')).toHaveAttribute(
            'href',
            '/automation/projects/3/templates/organization/uuid-1'
        );
    });

    it('asks for the templates of the type that match the filters', () => {
        renderSection({category: 'sales', query: 'lead'});

        expect(hoisted.useOrganizationTemplatesQuery).toHaveBeenLastCalledWith({
            category: 'sales',
            query: 'lead',
            type: 'PROJECT',
        });
    });

    it('leaves empty filters out of the query', () => {
        renderSection();

        expect(hoisted.useOrganizationTemplatesQuery).toHaveBeenLastCalledWith({
            category: undefined,
            query: undefined,
            type: 'PROJECT',
        });
    });

    it('shows the icons of known components and skips the others', () => {
        hoisted.templates = [makeTemplate({componentNames: ['iconless', 'slack', 'unknown']})];

        renderSection();

        expect(screen.getAllByTestId('icon').map((icon) => icon.textContent)).toEqual(['slack.svg']);
    });

    it('renders nothing without templates while the catalog is on', () => {
        renderSection();

        expect(screen.queryByText('Your organization')).not.toBeInTheDocument();
        expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
    });

    describe('with the catalog off', () => {
        beforeEach(() => {
            applicationInfoStore.setState({workflowTemplates: {enabled: false}});
        });

        it('says that no template is published', () => {
            renderSection();

            expect(screen.getByText('No templates published for your organization yet')).toBeInTheDocument();
        });

        it('says that nothing matches when a filter is active', () => {
            renderSection({query: 'nothing'});

            expect(screen.getByText('No matching templates')).toBeInTheDocument();
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });

        it('does not claim that no template is published while loading', () => {
            hoisted.isLoading = true;

            const {container} = renderSection();

            expect(container.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(3);
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });

        it('does not claim that no template is published when the templates fail to load', () => {
            hoisted.isError = true;

            renderSection();

            expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });
    });
});
