import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {act, mockScrollIntoView, render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import OrganizationTemplates from '../OrganizationTemplates';

vi.mock('@/components/LoadingDots', () => ({
    default: () => <p>Loading dots</p>,
}));

vi.mock('@/shared/layout/Header', () => ({
    default: ({title}: {title: string}) => <h1>{title}</h1>,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

interface TemplateI {
    categories: string[];
    createdBy: string | null;
    description: string;
    lastModifiedDate: number;
    name: string;
    republishable: boolean;
    sourceLastPublishedVersion: number | null;
    sourceProjectId: string | null;
    sourceProjectName: string | null;
    sourceWorkspaceName: string | null;
    type: OrganizationTemplateType;
    uuid: string;
}

interface GraphQlRequestI {
    operationName: string;
    variables: Record<string, unknown>;
}

const LAST_MODIFIED_DATE = new Date(2026, 11, 1, 10, 30).getTime();

const UNPUBLISH_DESCRIPTION = 'Unpublish Lead intake? Copies already imported stay in their workspaces.';

const LEAD_INTAKE: TemplateI = {
    categories: ['sales'],
    createdBy: 'admin@localhost.com',
    description: 'Collects new leads',
    lastModifiedDate: LAST_MODIFIED_DATE,
    name: 'Lead intake',
    republishable: true,
    sourceLastPublishedVersion: 2,
    sourceProjectId: '7',
    sourceProjectName: 'CRM',
    sourceWorkspaceName: 'Sales',
    type: OrganizationTemplateType.Workflow,
    uuid: 'lead-intake-uuid',
};

const BILLING: TemplateI = {
    ...LEAD_INTAKE,
    description: 'Sends invoices',
    name: 'Billing',
    type: OrganizationTemplateType.Project,
    uuid: 'billing-uuid',
};

let failingOperations: Set<string>;
let failingTypes: Set<OrganizationTemplateType>;
let pendingTypes: Set<OrganizationTemplateType>;
let queryClient: QueryClient;
let releaseMutation: (() => void) | undefined;
let requests: GraphQlRequestI[];
let templates: TemplateI[];
let withheldMutation: Promise<void> | undefined;

const executeOperation = ({operationName, variables}: GraphQlRequestI) => {
    switch (operationName) {
        case 'organizationTemplates':
            return templates.filter(({type}) => type === variables.type);
        case 'republishOrganizationTemplate':
            return true;
        case 'unpublishOrganizationTemplate':
            templates = templates.filter(({uuid}) => uuid !== variables.uuid);

            return true;
        case 'updateOrganizationTemplate':
            templates = templates.map((template) =>
                template.uuid === variables.uuid
                    ? {
                          ...template,
                          categories: variables.categories as string[],
                          description: variables.description as string,
                          name: variables.name as string,
                      }
                    : template
            );

            return true;
        default:
            throw new Error(`Unexpected operation ${operationName}`);
    }
};

const handleFetch = async (_url: string, {body}: {body: string}) => {
    const {query, variables} = JSON.parse(body);

    const [, operationType, operationName] = query.match(/(query|mutation) (\w+)/);

    requests.push({operationName, variables});

    if (operationType === 'mutation') {
        await withheldMutation;
    }

    if (pendingTypes.has(variables.type)) {
        await new Promise(() => {});
    }

    if (failingOperations.has(operationName) || failingTypes.has(variables.type)) {
        return {json: async () => ({errors: [{message: 'Refused by the server'}]}), ok: true};
    }

    const result = executeOperation({operationName, variables});

    return {json: async () => ({data: {[operationName]: result}}), ok: true};
};

const getRequests = (name: string) => requests.filter(({operationName}) => operationName === name);

const withholdMutation = () => {
    withheldMutation = new Promise((resolve) => {
        releaseMutation = resolve;
    });
};

const renderPage = () =>
    render(<OrganizationTemplates />, {
        wrapper: ({children}: {children: ReactNode}) => (
            <QueryClientProvider client={queryClient}>
                <TooltipProvider>{children}</TooltipProvider>
            </QueryClientProvider>
        ),
    });

const findRow = async (name: string) => (await screen.findByRole('cell', {name})).closest('tr')!;

const openMenu = async (name: string) => {
    await findRow(name);

    await userEvent.click(screen.getByRole('button', {name: `Actions for ${name}`}));
};

const chooseAction = async (name: string, action: string) => {
    await openMenu(name);

    await userEvent.click(await screen.findByRole('menuitem', {name: action}));
};

const getDescription = () => screen.getByRole('textbox', {name: /Description/});

const getName = () => screen.getByRole('textbox', {name: /Name/});

const typeName = async (name: string) => {
    await userEvent.clear(getName());
    await userEvent.type(getName(), name);
};

describe('OrganizationTemplates', () => {
    beforeEach(() => {
        mockScrollIntoView();

        failingOperations = new Set();
        failingTypes = new Set();
        pendingTypes = new Set();
        queryClient = new QueryClient({defaultOptions: {queries: {retryDelay: 1}}});
        releaseMutation = undefined;
        requests = [];
        templates = [LEAD_INTAKE, BILLING];
        withheldMutation = undefined;

        vi.stubGlobal('fetch', vi.fn(handleFetch));
    });

    afterEach(() => {
        releaseMutation?.();
        queryClient.clear();

        vi.unstubAllGlobals();
    });

    describe('table', () => {
        it('lists both types in one table sorted by name', async () => {
            renderPage();

            await findRow('Billing');

            const rows = screen.getAllByRole('row').slice(1);

            expect(rows.map((row) => within(row).getAllByRole('cell')[0].textContent)).toEqual([
                'Billing',
                'Lead intake',
            ]);
            expect(screen.getAllByRole('columnheader').map((header) => header.textContent)).toEqual([
                'Name',
                'Type',
                'Source',
                'Published by',
                'Last updated',
                '',
            ]);
            expect(getRequests('organizationTemplates').map(({variables}) => variables)).toEqual([
                {type: 'PROJECT'},
                {type: 'WORKFLOW'},
            ]);
        });

        it('shows the type, source, publisher and last update of a template', async () => {
            renderPage();

            const row = await findRow('Lead intake');

            const date = new Date(LAST_MODIFIED_DATE);

            expect(
                within(row)
                    .getAllByRole('cell')
                    .slice(1, 5)
                    .map((cell) => cell.textContent)
            ).toEqual([
                'Workflow',
                'Sales / CRM',
                'admin@localhost.com',
                `${date.toLocaleDateString()} ${date.toLocaleTimeString()}`,
            ]);
            expect(within(await findRow('Billing')).getByRole('cell', {name: 'Project'})).toBeInTheDocument();
        });

        it('shows Source deleted and a dash for an unknown publisher', async () => {
            templates = [
                {
                    ...LEAD_INTAKE,
                    createdBy: null,
                    republishable: false,
                    sourceProjectId: null,
                    sourceProjectName: null,
                    sourceWorkspaceName: null,
                },
            ];

            renderPage();

            const row = await findRow('Lead intake');

            expect(within(row).getByRole('cell', {name: 'Source deleted'})).toBeInTheDocument();
            expect(within(row).getByRole('cell', {name: '-'})).toBeInTheDocument();
        });

        it.each([
            [null, 'CRM', '- / CRM'],
            ['Sales', null, 'Sales / -'],
        ])('shows a dash for a missing source name (%s, %s)', async (workspaceName, projectName, source) => {
            templates = [{...LEAD_INTAKE, sourceProjectName: projectName, sourceWorkspaceName: workspaceName}];

            renderPage();

            expect(await screen.findByRole('cell', {name: source})).toBeInTheDocument();
        });

        it('explains how to publish the first template when there is none', async () => {
            templates = [];

            renderPage();

            expect(await screen.findByRole('heading', {name: 'No organization templates'})).toBeInTheDocument();
            expect(
                screen.getByText(
                    "To publish the first one, open a project's or workflow's menu and choose Publish to organization."
                )
            ).toBeInTheDocument();
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
        });

        it('shows neither the table nor the empty state while loading', () => {
            vi.stubGlobal(
                'fetch',
                vi.fn(() => new Promise(() => {}))
            );

            renderPage();

            expect(screen.queryByRole('table')).not.toBeInTheDocument();
            expect(screen.queryByText('No organization templates')).not.toBeInTheDocument();
        });

        it('offers to try again when the templates cannot be loaded', async () => {
            failingOperations.add('organizationTemplates');

            renderPage();

            const tryAgainButton = await screen.findByRole('button', {name: 'Try again'});

            expect(screen.getByText("Couldn't load the organization templates.")).toBeInTheDocument();
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
            expect(screen.queryByText('No organization templates')).not.toBeInTheDocument();

            failingOperations.clear();

            await userEvent.click(tryAgainButton);

            expect(await screen.findByRole('cell', {name: 'Billing'})).toBeInTheDocument();
        });
    });

    describe.each([
        [OrganizationTemplateType.Project, 'Lead intake'],
        [OrganizationTemplateType.Workflow, 'Billing'],
    ])('when only the %s query does not answer with data', (type, otherName) => {
        it('shows the error and no partial list if it fails', async () => {
            failingTypes.add(type);

            renderPage();

            expect(await screen.findByText("Couldn't load the organization templates.")).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Try again'})).toBeInTheDocument();
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
            expect(screen.queryByText(otherName)).not.toBeInTheDocument();
            expect(screen.queryByText('No organization templates')).not.toBeInTheDocument();
        });

        it('keeps showing the loader and no partial list while it is loading', async () => {
            pendingTypes.add(type);

            renderPage();

            await waitFor(() =>
                expect(
                    queryClient
                        .getQueryCache()
                        .findAll({queryKey: ['organizationTemplates']})
                        .filter((query) => query.state.status === 'success')
                ).toHaveLength(1)
            );

            expect(screen.getByText('Loading dots')).toBeInTheDocument();
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
            expect(screen.queryByText(otherName)).not.toBeInTheDocument();
            expect(screen.queryByText('No organization templates')).not.toBeInTheDocument();
        });
    });

    describe('republish', () => {
        it('republishes the template and loads the list again', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Republish');

            await waitFor(() => expect(getRequests('organizationTemplates')).toHaveLength(4));

            expect(getRequests('republishOrganizationTemplate').map(({variables}) => variables)).toEqual([
                {uuid: 'lead-intake-uuid'},
            ]);
        });

        it('does not offer a second republish while one is running', async () => {
            withholdMutation();
            renderPage();

            await chooseAction('Lead intake', 'Republish');

            await waitFor(() => expect(screen.getByRole('button', {name: 'Actions for Lead intake'})).toBeDisabled());

            await openMenu('Billing');

            expect(await screen.findByRole('menuitem', {name: 'Republish'})).toHaveAttribute('data-disabled');
        });

        it.each([
            [
                'its source is deleted',
                {sourceLastPublishedVersion: null, sourceProjectId: null},
                'The source of this template has been deleted.',
            ],
            [
                'its project has no published version',
                {sourceLastPublishedVersion: null},
                'The source project has no published version.',
            ],
            [
                'its workflow is not in the last published version',
                {},
                'The workflow is not in the last published version of the project.',
            ],
        ])('is disabled with the reason when %s', async (_case, changes, reason) => {
            templates = [{...LEAD_INTAKE, ...changes, republishable: false}];

            renderPage();

            await openMenu('Lead intake');

            const republishItem = await screen.findByRole('menuitem', {name: 'Republish'});

            expect(republishItem).toHaveAttribute('data-disabled');

            await userEvent.hover(republishItem.parentElement!);

            expect(await screen.findByRole('tooltip')).toHaveTextContent(reason);
        });

        it('hides the list instead of showing an outdated one when it cannot be loaded again', async () => {
            renderPage();

            await openMenu('Lead intake');

            failingOperations.add('organizationTemplates');

            await userEvent.click(await screen.findByRole('menuitem', {name: 'Republish'}));

            expect(await screen.findByRole('button', {name: 'Try again'})).toBeInTheDocument();
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
        });
    });

    describe('unpublish', () => {
        it('unpublishes the template after a confirmation', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Unpublish');

            const confirmation = await screen.findByRole('alertdialog');

            expect(within(confirmation).getByText(UNPUBLISH_DESCRIPTION)).toBeInTheDocument();
            expect(getRequests('unpublishOrganizationTemplate')).toHaveLength(0);

            await userEvent.click(within(confirmation).getByRole('button', {name: 'Unpublish'}));

            await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());

            expect(getRequests('unpublishOrganizationTemplate').map(({variables}) => variables)).toEqual([
                {uuid: 'lead-intake-uuid'},
            ]);
            expect(screen.queryByRole('cell', {name: 'Lead intake'})).not.toBeInTheDocument();
        });

        it('withdraws the confirmation when the list cannot be loaded again', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Unpublish');
            await screen.findByRole('alertdialog');

            failingOperations.add('organizationTemplates');

            await act(() => queryClient.invalidateQueries({queryKey: ['organizationTemplates']}));

            const tryAgainButton = await screen.findByRole('button', {name: 'Try again'});

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            failingOperations.clear();

            await userEvent.click(tryAgainButton);

            await screen.findByRole('cell', {hidden: true, name: 'Lead intake'});

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            await chooseAction('Lead intake', 'Unpublish');

            expect(await screen.findByRole('alertdialog')).toBeInTheDocument();
            expect(getRequests('unpublishOrganizationTemplate')).toHaveLength(0);
        });

        it('keeps the template when the confirmation is cancelled', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Unpublish');

            await userEvent.click(await screen.findByRole('button', {name: 'Cancel'}));

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            expect(getRequests('unpublishOrganizationTemplate')).toHaveLength(0);
        });
    });

    describe('edit details', () => {
        it('saves the changed details and closes the dialog', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Edit details');

            expect(getName()).toHaveValue('Lead intake');
            expect(getDescription()).toHaveValue('Collects new leads');

            await typeName('Lead capture');
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

            expect(getRequests('updateOrganizationTemplate').map(({variables}) => variables)).toEqual([
                {
                    categories: ['sales'],
                    description: 'Collects new leads',
                    name: 'Lead capture',
                    uuid: LEAD_INTAKE.uuid,
                },
            ]);
            expect(await screen.findByRole('cell', {name: 'Lead capture'})).toBeInTheDocument();
        });

        it('does not save blank or too long details', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Edit details');

            const saveButton = screen.getByRole('button', {name: 'Save'});

            expect(saveButton).toBeDisabled();

            await userEvent.clear(getDescription());

            expect(saveButton).toBeDisabled();

            await userEvent.type(getDescription(), 'Changed');
            await userEvent.clear(getName());

            expect(saveButton).toBeDisabled();

            await userEvent.click(getName());
            await userEvent.paste('a'.repeat(257));

            expect(screen.getByText('Name must not be longer than 256 characters')).toBeInTheDocument();
            expect(saveButton).toBeDisabled();
        });

        it('does not carry the edits of one template over to another', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Edit details');
            await typeName('Lead capture');
            await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));
            await chooseAction('Billing', 'Edit details');

            expect(getName()).toHaveValue('Billing');
            expect(getDescription()).toHaveValue('Sends invoices');
        });

        it('keeps the typed details when the list is loaded again', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Edit details');
            await typeName('Lead capture');

            templates = [{...LEAD_INTAKE, description: 'Changed elsewhere', name: 'Renamed elsewhere'}];

            await queryClient.invalidateQueries({queryKey: ['organizationTemplates']});

            expect(await screen.findByText('Renamed elsewhere')).toBeInTheDocument();
            expect(getName()).toHaveValue('Lead capture');
            expect(getDescription()).toHaveValue('Collects new leads');
        });

        it('keeps the typed details when the list cannot be loaded again', async () => {
            renderPage();

            await chooseAction('Lead intake', 'Edit details');
            await typeName('Lead capture');

            failingOperations.add('organizationTemplates');

            await queryClient.invalidateQueries({queryKey: ['organizationTemplates']});

            expect(await screen.findByText("Couldn't load the organization templates.")).toBeInTheDocument();
            expect(getName()).toHaveValue('Lead capture');
        });

        it('keeps the typed details when saving fails', async () => {
            failingOperations.add('updateOrganizationTemplate');

            renderPage();

            await chooseAction('Lead intake', 'Edit details');
            await typeName('Lead capture');
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(getRequests('organizationTemplates')).toHaveLength(4));
            await waitFor(() => expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled());

            expect(getName()).toHaveValue('Lead capture');
        });

        it('cannot be closed while saving', async () => {
            withholdMutation();
            renderPage();

            await chooseAction('Lead intake', 'Edit details');
            await typeName('Lead capture');
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(screen.getByRole('button', {name: 'Cancel'})).toBeDisabled());

            await userEvent.keyboard('{Escape}');

            expect(screen.getByRole('dialog')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Close'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
            expect(getName()).toBeDisabled();
        });
    });
});
