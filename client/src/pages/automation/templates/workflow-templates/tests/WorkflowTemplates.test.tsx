import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowTemplates from '../WorkflowTemplates';

import type {PreBuiltWorkflowTemplatesQuery} from '@/shared/middleware/graphql';

type WorkflowTemplateType = PreBuiltWorkflowTemplatesQuery['preBuiltWorkflowTemplates'][number];
type WorkflowTemplateComponentType = WorkflowTemplateType['components'][number];

const hoisted = vi.hoisted(() => ({
    hasData: true,
    isLoading: false,
    organizationTemplatesSection: vi.fn(),
    templates: [] as Array<unknown>,
    usePreBuiltWorkflowTemplatesQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    usePreBuiltWorkflowTemplatesQuery: (variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.usePreBuiltWorkflowTemplatesQuery(variables, options);

        const enabled = options?.enabled !== false;

        return {
            data: enabled && hoisted.hasData ? {preBuiltWorkflowTemplates: hoisted.templates} : undefined,
            error: null,
            isLoading: enabled && hoisted.isLoading,
        };
    },
}));

vi.mock('@/ee/pages/automation/templates/components/OrganizationTemplatesSection', () => ({
    default: (props: unknown) => {
        hoisted.organizationTemplatesSection(props);

        return <div data-testid="organization-templates" />;
    },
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

        hoisted.hasData = true;
        hoisted.isLoading = false;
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

    it('says nothing matched when a search query is active', () => {
        renderWorkflowTemplates('/?q=nothing+matches+this');

        expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
        expect(screen.getByText('Try a different search term or category.')).toBeInTheDocument();
    });

    it('says nothing matched when a category is selected', () => {
        renderWorkflowTemplates('/?category=marketing');

        expect(screen.getByText('No matching workflow templates')).toBeInTheDocument();
    });

    it('shows the organization templates that match the filters above the public ones in EE', () => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});

        renderWorkflowTemplates('/?category=sales&q=lead');

        expect(screen.getByTestId('organization-templates')).toBeInTheDocument();
        expect(hoisted.organizationTemplatesSection).toHaveBeenLastCalledWith({
            category: 'sales',
            query: 'lead',
            type: 'WORKFLOW',
        });
    });

    it('does not mount the organization templates in CE', () => {
        renderWorkflowTemplates();

        expect(hoisted.organizationTemplatesSection).not.toHaveBeenCalled();
    });

    it('neither loads nor shows the public catalog when it is turned off', () => {
        applicationInfoStore.setState({
            application: {edition: EditionType.EE},
            workflowTemplates: {enabled: false},
        });

        hoisted.isLoading = true;

        renderWorkflowTemplates();

        expect(hoisted.usePreBuiltWorkflowTemplatesQuery).toHaveBeenCalled();
        expect(hoisted.usePreBuiltWorkflowTemplatesQuery).not.toHaveBeenCalledWith(
            expect.anything(),
            expect.not.objectContaining({enabled: false})
        );
        expect(screen.getByTestId('organization-templates')).toBeInTheDocument();
        expect(screen.queryByText('No workflow templates')).not.toBeInTheDocument();
        expect(document.querySelectorAll('[data-slot="skeleton"]')).toHaveLength(0);
    });
});
