import {TemplateSource} from '@/shared/middleware/graphql';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {act, render, screen, userEvent} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowTemplate from '../WorkflowTemplate';

interface ImportVariablesI {
    projectId: string;
}

type ImportSuccessHandlerType = (data: {importWorkflowTemplate: string}, variables: ImportVariablesI) => void;

const hoisted = vi.hoisted(() => ({
    captureProjectWorkflowCreatedFromTemplate: vi.fn(),
    completeImport: (() => {}) as ImportSuccessHandlerType,
    importDeferred: false,
    importPending: false,
    importSucceeded: false,
    isTenantAdmin: true,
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

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({
    useIsTenantAdmin: () => hoisted.isTenantAdmin,
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({
        captureProjectWorkflowCreatedFromTemplate: hoisted.captureProjectWorkflowCreatedFromTemplate,
    }),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useImportWorkflowTemplateMutation: (options: {onSuccess: ImportSuccessHandlerType}) => {
        hoisted.completeImport = options.onSuccess;

        return {
            isPending: hoisted.importPending,
            isSuccess: hoisted.importSucceeded,
            mutate: hoisted.mutate.mockImplementation((variables: ImportVariablesI) => {
                if (!hoisted.importDeferred) {
                    options.onSuccess({importWorkflowTemplate: 'workflow-9'}, variables);
                }
            }),
        };
    },
    useWorkflowTemplateQuery: hoisted.useWorkflowTemplateQuery,
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetProjectQuery: () => ({data: {id: 3, name: 'Target Project'}}),
}));

vi.mock('@/pages/automation/projects/components/ProjectDialog', () => ({
    default: ({triggerNode}: {triggerNode: ReactNode}) => triggerNode,
}));

vi.mock('@/pages/automation/template/workflow-template/components/ProjectsComboBox', () => ({
    default: ({disabled, onChange}: {disabled?: boolean; onChange: (item: {value: number}) => void}) =>
        [5, 6].map((projectId) => (
            <button disabled={disabled} key={projectId} onClick={() => onChange({value: projectId})} type="button">
                {`Project ${projectId}`}
            </button>
        )),
}));

const renderWorkflowTemplate = (source = TemplateSource.Prebuilt, state?: {templatesSearch: string}) =>
    render(
        <MemoryRouter initialEntries={[{pathname: '/', state}]}>
            <WorkflowTemplate fromInternalFlow source={source} />
        </MemoryRouter>
    );

describe('WorkflowTemplate', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.importDeferred = false;
        hoisted.importPending = false;
        hoisted.importSucceeded = false;
        hoisted.isTenantAdmin = true;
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

    it.each([
        {params: {id: 'workflow-uuid', projectId: '3'}, source: TemplateSource.Prebuilt},
        {params: {id: 'workflow-uuid'}, source: TemplateSource.Shared},
        {params: {projectId: '3', uuid: 'workflow-uuid'}, source: TemplateSource.Organization},
    ])('should offer a retry when a $source template fails to load', async ({params, source}) => {
        const refetch = vi.fn();

        hoisted.params = params;
        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: undefined,
            error: new Error('Failed to fetch'),
            isError: true,
            refetch,
        });

        renderWorkflowTemplate(source);

        expect(screen.getByText("Couldn't load this template")).toBeInTheDocument();
        expect(screen.getByText('Failed to fetch. Check your connection and try again.')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Import now'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(refetch).toHaveBeenCalledTimes(1);
    });

    it('should show the retry in progress while the template reloads', () => {
        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: undefined,
            error: new Error('Failed to fetch'),
            isError: true,
            isFetching: true,
        });

        renderWorkflowTemplate();

        expect(screen.getByRole('button', {name: 'Trying again…'})).toBeDisabled();
    });

    it.each([
        {href: '/automation/projects/3/templates', label: 'Back to workflow templates', projectId: '3'},
        {href: '/automation/projects', label: 'Back to Projects', projectId: undefined},
    ])('should link to $href when the server returns no template', ({href, label, projectId}) => {
        hoisted.params = {id: 'workflow-uuid', projectId};
        hoisted.useWorkflowTemplateQuery.mockReturnValue({data: {workflowTemplate: null}});

        renderWorkflowTemplate();

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: label})).toHaveAttribute('href', href);
    });

    it.each([
        {isLoading: true, state: 'loading'},
        {isLoading: false, state: 'paused offline'},
    ])('should announce that the template is loading and offer no import while the query is $state', ({isLoading}) => {
        hoisted.useWorkflowTemplateQuery.mockReturnValue({data: undefined, isLoading, isPending: true});

        renderWorkflowTemplate();

        expect(screen.getByRole('status')).toHaveTextContent('Loading template');
        expect(screen.queryByText('Template not found')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Import now'})).not.toBeInTheDocument();
    });

    it('should keep the loaded template when a background refetch fails', () => {
        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: {workflowTemplate: {components: [], description: 'Template description', workflow: null}},
            error: new Error('Failed to fetch'),
            isError: true,
        });

        renderWorkflowTemplate();

        expect(screen.getByText('Template description')).toBeInTheDocument();
        expect(screen.queryByText("Couldn't load this template")).not.toBeInTheDocument();
    });

    it('should replace an organization template already shown once it is unpublished', () => {
        hoisted.params = {projectId: '3', uuid: 'workflow-uuid'};

        const {rerender} = renderWorkflowTemplate(TemplateSource.Organization);

        expect(screen.getByRole('button', {name: 'Import now'})).toBeEnabled();

        hoisted.useWorkflowTemplateQuery.mockReturnValue({
            data: {workflowTemplate: {components: [], description: 'Template description', workflow: null}},
            error: new GraphQLResponseError('Not found', {errorCode: 'error.project.115'}),
            isError: true,
        });

        rerender(
            <MemoryRouter>
                <WorkflowTemplate fromInternalFlow source={TemplateSource.Organization} />
            </MemoryRouter>
        );

        expect(screen.getByText('Template not found')).toBeInTheDocument();
        expect(screen.queryByText('Template description')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Import now'})).not.toBeInTheDocument();
    });

    it.each([
        {error: new GraphQLResponseError('Not found', {errorCode: 'error.project.115'})},
        {error: new Error('Failed to fetch')},
    ])('should return to the gallery with the filters it was opened from after "$error.message"', ({error}) => {
        hoisted.params = {projectId: '3', uuid: 'workflow-uuid'};
        hoisted.useWorkflowTemplateQuery.mockReturnValue({data: undefined, error, isError: true});

        renderWorkflowTemplate(TemplateSource.Organization, {templatesSearch: '?category=sales&q=lead'});

        expect(screen.getByRole('link', {name: 'Back to workflow templates'})).toHaveAttribute(
            'href',
            '/automation/projects/3/templates?category=sales&q=lead'
        );
    });

    it('should open the project the workflow was imported into when the selection changed since', async () => {
        hoisted.importDeferred = true;
        hoisted.params = {id: 'workflow-uuid'};

        renderWorkflowTemplate(TemplateSource.Shared);

        await userEvent.click(screen.getByRole('button', {name: 'Project 5'}));
        await userEvent.click(screen.getByRole('button', {name: 'Import now'}));
        await userEvent.click(screen.getByRole('button', {name: 'Project 6'}));

        act(() => hoisted.completeImport({importWorkflowTemplate: 'workflow-9'}, hoisted.mutate.mock.calls[0][0]));

        expect(hoisted.navigate).toHaveBeenCalledWith('/automation/projects/5/project-workflows/workflow-9');
    });

    it.each([{importPending: false}, {importPending: true}])(
        'should lock the project picker only while the import is running: $importPending',
        ({importPending}) => {
            hoisted.importPending = importPending;
            hoisted.params = {id: 'workflow-uuid'};

            renderWorkflowTemplate(TemplateSource.Shared);

            for (const name of ['Project 5', 'Create Project']) {
                expect(screen.getByRole('button', {name}).hasAttribute('disabled')).toBe(importPending);
            }
        }
    );

    it.each([
        {importPending: true, importSucceeded: false},
        {importPending: false, importSucceeded: true},
    ])('should not import twice: $importPending, $importSucceeded', (importState) => {
        Object.assign(hoisted, importState);

        renderWorkflowTemplate();

        expect(screen.getByRole('button', {name: 'Importing…'})).toBeDisabled();
    });

    it('should ask for an organization admin when another user opens the template', () => {
        hoisted.isTenantAdmin = false;

        renderWorkflowTemplate();

        expect(screen.getByRole('button', {name: 'Import now'})).toBeDisabled();
        expect(screen.getByText('Importing this template currently needs an organization admin.')).toBeInTheDocument();
    });

    it('should not retry a missing organization template and retry other errors three times', () => {
        renderWorkflowTemplate(TemplateSource.Organization);

        const {retry} = hoisted.useWorkflowTemplateQuery.mock.calls[0][1];

        expect(retry(0, new GraphQLResponseError('Not found', {errorCode: 'error.project.115'}))).toBe(false);
        expect(retry(2, new Error('Failed to fetch'))).toBe(true);
        expect(retry(3, new Error('Failed to fetch'))).toBe(false);
    });
});
