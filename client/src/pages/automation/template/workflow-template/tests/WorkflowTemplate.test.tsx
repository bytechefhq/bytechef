import {TemplateSource} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowTemplate from '../WorkflowTemplate';

const hoisted = vi.hoisted(() => ({
    captureProjectWorkflowCreatedFromTemplate: vi.fn(),
    mutate: vi.fn(),
    navigate: vi.fn(),
    params: {} as Record<string, string | undefined>,
    useWorkflowTemplateQuery: vi.fn(),
}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');

    return {
        ...actual,
        useNavigate: () => hoisted.navigate,
        useParams: () => hoisted.params,
    };
});

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureProjectWorkflowCreatedFromTemplate: hoisted.captureProjectWorkflowCreatedFromTemplate,
    }),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useImportWorkflowTemplateMutation: (options: {onSuccess: (data: {importWorkflowTemplate: string}) => void}) => ({
        mutate: hoisted.mutate.mockImplementation(() => options.onSuccess({importWorkflowTemplate: 'workflow-9'})),
    }),
    useWorkflowTemplateQuery: hoisted.useWorkflowTemplateQuery,
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetProjectQuery: () => ({data: {id: 3, name: 'Target Project'}}),
}));

vi.mock('@/pages/automation/projects/components/ProjectDialog', () => ({default: () => null}));

vi.mock('@/pages/automation/template/workflow-template/components/ProjectsComboBox', () => ({default: () => null}));

const renderWorkflowTemplate = (source = TemplateSource.Prebuilt) =>
    render(
        <MemoryRouter>
            <WorkflowTemplate fromInternalFlow source={source} />
        </MemoryRouter>
    );

describe('WorkflowTemplate', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.params = {id: 'workflow-uuid', projectId: '3'};

        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: {workflowTemplate: {components: [], description: 'Template description', workflow: null}},
        });
    });

    it.each([
        {params: {id: 'workflow-uuid', projectId: '3'}, source: TemplateSource.Prebuilt},
        {params: {id: 'workflow-uuid', projectId: '3'}, source: TemplateSource.Shared},
        {params: {projectId: '3', uuid: 'workflow-uuid'}, source: TemplateSource.Organization},
    ])('should import a $source template into the selected project', async ({params, source}) => {
        hoisted.params = params;

        renderWorkflowTemplate(source);

        expect(hoisted.useWorkflowTemplateQuery).toHaveBeenCalledWith(
            {id: 'workflow-uuid', source},
            {retry: expect.any(Function)}
        );

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.mutate).toHaveBeenCalledWith({
            projectId: '3',
            source,
            workflowUuid: 'workflow-uuid',
        });
    });

    it('should capture analytics and open the imported workflow on successful import', async () => {
        renderWorkflowTemplate();

        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));

        expect(hoisted.captureProjectWorkflowCreatedFromTemplate).toHaveBeenCalledTimes(1);
        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/3/project-workflows/workflow-9');
    });

    it.each([
        {extensions: {classification: 'NOT_FOUND'}},
        {extensions: {classification: 'BAD_REQUEST', errorCode: 'error.project.115'}},
    ])('should say an organization template was not found for $extensions', ({extensions}) => {
        hoisted.params = {projectId: '3', uuid: 'workflow-uuid'};
        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: undefined,
            error: new GraphQLResponseError('Organization template id=workflow-uuid not found', extensions),
        });

        renderWorkflowTemplate(TemplateSource.Organization);

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.getByText('It may have been unpublished.')).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Back to workflow templates'})).toHaveAttribute(
            'href',
            '/automation/projects/3/templates'
        );
    });

    it('should keep the page of a shared template as it is when the template is not found', () => {
        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: undefined,
            error: new GraphQLResponseError('Not found', {classification: 'NOT_FOUND'}),
        });

        renderWorkflowTemplate(TemplateSource.Shared);

        expect(screen.queryByText('Template not found')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Import now'})).toBeInTheDocument();
    });

    it('should not retry a missing organization template and retry other errors three times', () => {
        renderWorkflowTemplate(TemplateSource.Organization);

        const {retry} = hoisted.useWorkflowTemplateQuery.mock.calls[0][1];

        expect(retry(0, new GraphQLResponseError('Not found', {errorCode: 'error.project.115'}))).toBe(false);
        expect(retry(2, new Error('Failed to fetch'))).toBe(true);
        expect(retry(3, new Error('Failed to fetch'))).toBe(false);
    });
});
