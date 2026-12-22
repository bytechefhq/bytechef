import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import OrganizationTemplatesSection from '@/ee/pages/automation/templates/components/OrganizationTemplatesSection';
import {OrganizationTemplateType, OrganizationTemplatesQuery} from '@/shared/middleware/graphql';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

type OrganizationTemplateItemType = OrganizationTemplatesQuery['organizationTemplates'][number];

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
    hasOrganizationTemplates = false,
    isError = false,
    isFetching = false,
    isLoading = false,
    onRetry = vi.fn(),
    organizationTemplates = [] as OrganizationTemplateItemType[],
    url = '/automation/projects/templates',
} = {}) => {
    const section = (
        <OrganizationTemplatesSection
            hasOrganizationTemplates={hasOrganizationTemplates || organizationTemplates.length > 0}
            isError={isError}
            isFetching={isFetching}
            isLoading={isLoading}
            onRetry={onRetry}
            organizationTemplates={organizationTemplates}
        />
    );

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
        applicationInfoStore.setState({application: {edition: EditionType.EE}, workflowTemplates: {enabled: true}});
    });

    it('shows a heading and a linked card for every template', () => {
        renderSection({
            organizationTemplates: [makeTemplate(), makeTemplate({name: 'Lead scoring', uuid: 'uuid-2'})],
        });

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
        renderSection({
            organizationTemplates: [makeTemplate({type: OrganizationTemplateType.Workflow})],
            url: '/automation/projects/3/templates',
        });

        expect(screen.getByRole('link')).toHaveAttribute(
            'href',
            '/automation/projects/3/templates/organization/uuid-1'
        );
    });

    it('shows the icons of known components and skips the others', () => {
        renderSection({
            organizationTemplates: [makeTemplate({componentNames: ['iconless', 'slack', 'unknown']})],
        });

        expect(screen.getAllByTestId('icon').map((icon) => icon.textContent)).toEqual(['slack.svg']);
    });

    it('renders nothing without templates while the catalog is on', () => {
        renderSection();

        expect(screen.queryByText('Your organization')).not.toBeInTheDocument();
        expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
    });

    it('says inside the section that the templates failed to load while the catalog is on', () => {
        renderSection({isError: true});

        expect(screen.getByRole('region', {name: 'Your organization'})).toHaveTextContent(
            "Couldn't load your organization's templates"
        );
    });

    it.each([{catalogEnabled: true}, {catalogEnabled: false}])(
        'offers to load the templates again after a failure: $catalogEnabled',
        async ({catalogEnabled}) => {
            applicationInfoStore.setState({workflowTemplates: {enabled: catalogEnabled}});

            const onRetry = vi.fn();

            renderSection({isError: true, onRetry});

            await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

            expect(onRetry).toHaveBeenCalledTimes(1);
        }
    );

    it('shows the retry in progress', () => {
        renderSection({isError: true, isFetching: true});

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    describe('with the catalog off', () => {
        beforeEach(() => {
            applicationInfoStore.setState({workflowTemplates: {enabled: false}});
        });

        it('says that no template is published', () => {
            renderSection();

            expect(screen.getByText('No templates published for your organization yet')).toBeInTheDocument();
        });

        it('says that nothing matches when templates exist but none is left', () => {
            renderSection({hasOrganizationTemplates: true});

            expect(screen.getByText('No matching templates')).toBeInTheDocument();
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });

        it('does not claim that no template is published while loading', () => {
            const {container} = renderSection({isLoading: true});

            expect(container.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(3);
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });

        it('does not claim that no template is published when the templates fail to load', () => {
            renderSection({isError: true});

            expect(screen.getByText("Couldn't load your organization's templates")).toBeInTheDocument();
            expect(screen.queryByText('No templates published for your organization yet')).not.toBeInTheDocument();
        });
    });
});
