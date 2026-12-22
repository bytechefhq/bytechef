import {OrganizationTemplateType, TemplateSource} from '@/shared/middleware/graphql';
import {act, mockScrollIntoView, render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import OrganizationTemplatePublishDialog from '../OrganizationTemplatePublishDialog';

interface TemplateI {
    categories: string[];
    description: string;
    name: string;
    republishable: boolean;
    snapshotDate: number;
    sourceLastPublishedVersion: number | null;
    sourceProjectVersion: number;
    uuid: string;
}

interface GraphQlRequestI {
    operationName: string;
    variables: Record<string, unknown>;
}

const SNAPSHOT_DATE = new Date(2026, 11, 1, 10, 30).getTime();

const WARNING =
    'The definition is shared as is. Values typed into parameters, script code and agent prompts travel with it to every workspace in your organization.';
const PROJECT_NOTE =
    "Data syncs and the project's own name and description are taken as they are now, not from the published version.";
const NOT_PUBLISHED_REASON = 'Publish the project first: it has no published version';
const UNSAVED_DETAILS_HINT = 'Save the changed details before you republish.';

const PUBLISHED_TEMPLATE: TemplateI = {
    categories: ['sales'],
    description: 'Collects new leads',
    name: 'Lead intake',
    republishable: true,
    snapshotDate: SNAPSHOT_DATE,
    sourceLastPublishedVersion: 2,
    sourceProjectVersion: 2,
    uuid: 'template-uuid',
};

const onClose = vi.fn();

let failingOperations: Set<string>;
let publishRefusalReason: string | null;
let queryClient: QueryClient;
let releaseMutation: (() => void) | undefined;
let requests: GraphQlRequestI[];
let template: TemplateI | null;
let withheldMutation: Promise<void> | undefined;

const executeOperation = ({operationName, variables}: GraphQlRequestI) => {
    switch (operationName) {
        case 'organizationTemplateBySource':
            return template;
        case 'organizationTemplatePublishRefusal':
            return publishRefusalReason;
        case 'publishProjectOrganizationTemplate':
        case 'publishWorkflowOrganizationTemplate':
            template = {
                ...PUBLISHED_TEMPLATE,
                categories: variables.categories as string[],
                description: variables.description as string,
                name: variables.name as string,
            };

            return template.uuid;
        case 'republishOrganizationTemplate':
            template = {...template!, sourceProjectVersion: template!.sourceLastPublishedVersion!};

            return true;
        case 'unpublishOrganizationTemplate':
            template = null;

            return true;
        case 'updateOrganizationTemplate':
            template = {
                ...template!,
                categories: variables.categories as string[],
                description: variables.description as string,
                name: variables.name as string,
            };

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

    if (failingOperations.has(operationName)) {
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

const renderDialog = (props: {defaultName?: string; type?: OrganizationTemplateType; workflowUuid?: string} = {}) => {
    const {defaultName = 'Lead intake', type = OrganizationTemplateType.Workflow} = props;

    return render(
        <OrganizationTemplatePublishDialog
            defaultName={defaultName}
            onClose={onClose}
            projectId={7}
            type={type}
            workflowUuid={type === OrganizationTemplateType.Workflow ? 'workflow-uuid' : undefined}
        />,
        {
            wrapper: ({children}: {children: ReactNode}) => (
                <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
            ),
        }
    );
};

const findButton = (name: string) => screen.findByRole('button', {name});

const getDescription = () => screen.getByRole('textbox', {name: /Description/});

const getName = () => screen.getByRole('textbox', {name: /Name/});

describe('OrganizationTemplatePublishDialog', () => {
    beforeEach(() => {
        mockScrollIntoView();

        failingOperations = new Set();
        publishRefusalReason = null;
        queryClient = new QueryClient({defaultOptions: {queries: {retryDelay: 1}}});
        releaseMutation = undefined;
        requests = [];
        template = null;
        withheldMutation = undefined;

        onClose.mockReset();

        vi.stubGlobal('fetch', vi.fn(handleFetch));
    });

    afterEach(() => {
        releaseMutation?.();
        queryClient.clear();

        vi.unstubAllGlobals();
    });

    const failNextLoads = () => failingOperations.add('organizationTemplateBySource');

    const expectOnlyLoadError = async () => {
        expect(await findButton('Try again')).toBeInTheDocument();

        for (const name of ['Publish', 'Republish', 'Save details', 'Unpublish']) {
            expect(screen.queryByRole('button', {name})).not.toBeInTheDocument();
        }

        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
        expect(screen.queryByText(/Published from version/)).not.toBeInTheDocument();
    };

    const tryAgain = async () => {
        failingOperations.clear();

        await userEvent.click(screen.getByRole('button', {name: 'Try again'}));
    };

    describe('when the template cannot be loaded again', () => {
        it('does not offer Publish after a successful publish', async () => {
            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');
            await waitFor(() => expect(publishButton).toBeEnabled());

            failNextLoads();

            await userEvent.click(publishButton);

            await expectOnlyLoadError();

            expect(getRequests('publishWorkflowOrganizationTemplate')).toHaveLength(1);

            template!.description = 'Changed on the server';

            await tryAgain();

            expect(await findButton('Republish')).toBeInTheDocument();
            expect(getDescription()).toHaveValue('Changed on the server');
        });

        it('does not show the old details after a successful save', async () => {
            template = {...PUBLISHED_TEMPLATE};

            renderDialog();

            const saveButton = await findButton('Save details');

            await userEvent.type(getName(), ' 2');

            failNextLoads();

            await userEvent.click(saveButton);

            await expectOnlyLoadError();

            template!.name = 'Changed on the server';

            await tryAgain();

            expect(await findButton('Save details')).toBeDisabled();
            expect(getName()).toHaveValue('Changed on the server');
        });

        it('does not show the removed template after a successful unpublish', async () => {
            template = {...PUBLISHED_TEMPLATE};

            renderDialog({defaultName: 'Workflow name'});

            await userEvent.click(await findButton('Unpublish'));

            const alertDialog = within(await screen.findByRole('alertdialog'));

            failNextLoads();

            await userEvent.click(alertDialog.getByRole('button', {name: 'Unpublish'}));

            await expectOnlyLoadError();

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            await tryAgain();

            expect(await findButton('Publish')).toBeInTheDocument();
            expect(getName()).toHaveValue('Workflow name');
        });

        it('keeps unsaved edits over a failed background refetch', async () => {
            template = {...PUBLISHED_TEMPLATE};

            renderDialog();

            await findButton('Save details');
            await userEvent.type(getName(), ' 2');

            failNextLoads();

            await act(() => queryClient.invalidateQueries({queryKey: ['organizationTemplateBySource']}));

            await expectOnlyLoadError();
            await tryAgain();

            await waitFor(() => expect(screen.getByRole('button', {name: 'Save details'})).toBeEnabled());

            expect(getName()).toHaveValue('Lead intake 2');
        });

        it('withdraws the unpublish confirmation when a background refetch fails', async () => {
            template = {...PUBLISHED_TEMPLATE};

            renderDialog();

            await userEvent.click(await findButton('Unpublish'));
            await screen.findByRole('alertdialog');

            failNextLoads();

            await act(() => queryClient.invalidateQueries({queryKey: ['organizationTemplateBySource']}));

            await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());
            await expectOnlyLoadError();

            await tryAgain();

            const unpublishButton = await screen.findByRole('button', {hidden: true, name: 'Unpublish'});

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();

            await userEvent.click(unpublishButton);

            expect(await screen.findByRole('alertdialog')).toBeInTheDocument();
            expect(getRequests('unpublishOrganizationTemplate')).toHaveLength(0);
        });
    });

    it('cannot be closed while a mutation is pending', async () => {
        withholdMutation();
        renderDialog();

        const publishButton = await findButton('Publish');

        await userEvent.type(getDescription(), 'Collects new leads');
        await userEvent.click(publishButton);

        await waitFor(() => expect(screen.getByRole('button', {name: 'Cancel'})).toBeDisabled());

        expect(screen.queryByRole('button', {name: 'Close'})).not.toBeInTheDocument();

        await userEvent.keyboard('{Escape}');
        await userEvent.click(document.querySelector('[data-slot="dialog-overlay"]')!, {pointerEventsCheck: 0});

        expect(onClose).not.toHaveBeenCalled();

        releaseMutation!();

        await findButton('Republish');
        await userEvent.click(screen.getByRole('button', {name: 'Close'}));

        expect(onClose).toHaveBeenCalledTimes(1);
    });

    describe('when the source is not a template yet', () => {
        it('requires a description', async () => {
            renderDialog();

            const publishButton = await findButton('Publish');

            expect(getName()).toHaveValue('Lead intake');
            expect(publishButton).toBeDisabled();

            await userEvent.type(getDescription(), '   ');

            expect(publishButton).toBeDisabled();

            await userEvent.type(getDescription(), 'Collects new leads');

            await waitFor(() => expect(publishButton).toBeEnabled());
        });

        it('requires a name', async () => {
            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');

            await waitFor(() => expect(publishButton).toBeEnabled());

            await userEvent.clear(getName());

            expect(getName()).toHaveValue('');
            expect(publishButton).toBeDisabled();

            await userEvent.type(getName(), '  ');

            expect(publishButton).toBeDisabled();
        });

        it('refuses a name longer than 256 characters and says why', async () => {
            renderDialog({defaultName: 'n'.repeat(257)});

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');

            expect(publishButton).toBeDisabled();
            expect(getName()).toBeInvalid();
            expect(getName()).toHaveAccessibleDescription('Name must not be longer than 256 characters');

            await userEvent.type(getName(), '{Backspace}');

            await waitFor(() => expect(publishButton).toBeEnabled());

            expect(getName()).toBeValid();
        });

        it('warns that the definition is shared as is', async () => {
            renderDialog();

            expect(await screen.findByText(WARNING)).toBeInTheDocument();
        });

        it('publishes a workflow with its details and shows the published state', async () => {
            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');
            await userEvent.click(screen.getByRole('button', {name: 'Categories'}));

            expect(screen.queryByRole('option', {name: 'All'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('option', {name: 'Sales'}));
            await userEvent.keyboard('{Escape}');
            await userEvent.click(publishButton);

            expect(await findButton('Republish')).toBeInTheDocument();
            expect(getRequests('publishWorkflowOrganizationTemplate')).toEqual([
                {
                    operationName: 'publishWorkflowOrganizationTemplate',
                    variables: {
                        categories: ['sales'],
                        description: 'Collects new leads',
                        name: 'Lead intake',
                        projectId: '7',
                        workflowUuid: 'workflow-uuid',
                    },
                },
            ]);
            expect(screen.queryByRole('button', {name: 'Publish'})).not.toBeInTheDocument();
            expect(onClose).not.toHaveBeenCalled();
        });

        it('publishes a project with its details', async () => {
            renderDialog({type: OrganizationTemplateType.Project});

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');
            await userEvent.click(publishButton);

            await findButton('Republish');

            expect(getRequests('publishProjectOrganizationTemplate')[0].variables).toEqual({
                categories: [],
                description: 'Collects new leads',
                name: 'Lead intake',
                projectId: '7',
            });
            expect(getRequests('publishWorkflowOrganizationTemplate')).toHaveLength(0);
        });

        it('notes for projects only what is not taken from the published version', async () => {
            const {unmount} = renderDialog({type: OrganizationTemplateType.Project});

            expect(await screen.findByText(PROJECT_NOTE)).toBeInTheDocument();

            unmount();
            renderDialog();

            await findButton('Publish');

            expect(screen.queryByText(PROJECT_NOTE)).not.toBeInTheDocument();
        });

        it.each([
            NOT_PUBLISHED_REASON,
            'Publish the project first: this workflow is not in its last published version',
            'A code workflow can only be published together with its whole project',
        ])('disables Publish and shows the reason of the server: %s', async (reason) => {
            publishRefusalReason = reason;

            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');

            expect(await screen.findByText(reason)).toBeInTheDocument();
            expect(publishButton).toBeDisabled();
            expect(publishButton).toHaveAccessibleDescription(reason);
        });

        it('leaves the decision to the server when the refusal check fails', async () => {
            failingOperations.add('organizationTemplatePublishRefusal');

            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');

            await waitFor(() => expect(publishButton).toBeEnabled());
        });

        it('sends one publish request while publishing and keeps the details after a failure', async () => {
            failingOperations.add('publishWorkflowOrganizationTemplate');

            withholdMutation();
            renderDialog();

            const publishButton = await findButton('Publish');

            await userEvent.type(getDescription(), 'Collects new leads');
            await userEvent.click(publishButton);

            await waitFor(() => expect(publishButton).toBeDisabled());

            expect(getDescription()).toBeDisabled();

            releaseMutation!();

            await waitFor(() => expect(publishButton).toBeEnabled());

            expect(getDescription()).toHaveValue('Collects new leads');
            expect(getRequests('publishWorkflowOrganizationTemplate')).toHaveLength(1);
        });

        it('offers another attempt instead of Publish when the template cannot be loaded', async () => {
            failingOperations.add('organizationTemplateBySource');

            renderDialog();

            const tryAgainButton = await findButton('Try again');

            expect(screen.queryByRole('button', {name: 'Publish'})).not.toBeInTheDocument();

            failingOperations.clear();

            await userEvent.click(tryAgainButton);

            expect(await findButton('Publish')).toBeInTheDocument();
        });
    });

    describe('when the source is a template', () => {
        beforeEach(() => {
            template = {...PUBLISHED_TEMPLATE};
        });

        it('shows the published version, the snapshot date and the saved details', async () => {
            renderDialog({defaultName: 'Renamed workflow'});

            const snapshotDate = new Date(SNAPSHOT_DATE);

            expect(
                await screen.findByText(
                    `Published from version 2 on ${snapshotDate.toLocaleDateString()} ${snapshotDate.toLocaleTimeString()}`
                )
            ).toBeInTheDocument();
            expect(getName()).toHaveValue('Lead intake');
            expect(getDescription()).toHaveValue('Collects new leads');
            expect(screen.getByText(WARNING)).toBeInTheDocument();
            expect(screen.queryByText(/has been published since/)).not.toBeInTheDocument();
        });

        it('hints at a newer published version until the template is republished', async () => {
            template!.sourceLastPublishedVersion = 4;

            renderDialog();

            expect(await screen.findByText('Version 4 has been published since.')).toBeInTheDocument();

            await waitFor(() => expect(screen.getByRole('button', {name: 'Republish'})).toBeEnabled());

            await userEvent.click(screen.getByRole('button', {name: 'Republish'}));

            expect(await screen.findByText(/Published from version 4 on/)).toBeInTheDocument();
            expect(screen.queryByText(/has been published since/)).not.toBeInTheDocument();
            expect(getRequests('republishOrganizationTemplate')[0].variables).toEqual({uuid: 'template-uuid'});
        });

        it('saves changed details without taking a new snapshot', async () => {
            renderDialog();

            const saveButton = await findButton('Save details');

            expect(saveButton).toBeDisabled();

            await userEvent.clear(getDescription());

            expect(saveButton).toBeDisabled();

            await userEvent.type(getDescription(), 'Routes new leads');
            await userEvent.click(saveButton);

            await waitFor(() => expect(getRequests('updateOrganizationTemplate')).toHaveLength(1));
            await waitFor(() => expect(getDescription()).toBeEnabled());

            expect(getRequests('updateOrganizationTemplate')[0].variables).toEqual({
                categories: ['sales'],
                description: 'Routes new leads',
                name: 'Lead intake',
                uuid: 'template-uuid',
            });
            expect(getRequests('republishOrganizationTemplate')).toHaveLength(0);
            expect(getDescription()).toHaveValue('Routes new leads');
            expect(saveButton).toBeDisabled();
        });

        it('keeps a category the client does not know', async () => {
            template!.categories = ['legal'];

            renderDialog();

            const saveButton = await findButton('Save details');

            expect(screen.getByText('legal')).toBeInTheDocument();

            await userEvent.type(getName(), ' 2');
            await userEvent.click(saveButton);

            await waitFor(() => expect(getRequests('updateOrganizationTemplate')).toHaveLength(1));

            expect(getRequests('updateOrganizationTemplate')[0].variables.categories).toEqual(['legal']);
        });

        it('asks to save changed details before republishing', async () => {
            renderDialog();

            const republishButton = await findButton('Republish');

            await waitFor(() => expect(republishButton).toBeEnabled());

            await userEvent.type(getName(), ' 2');

            expect(republishButton).toBeDisabled();
            expect(republishButton).toHaveAccessibleDescription(UNSAVED_DETAILS_HINT);

            await userEvent.click(screen.getByRole('button', {name: 'Save details'}));

            await waitFor(() => expect(republishButton).toBeEnabled());

            expect(screen.queryByText(UNSAVED_DETAILS_HINT)).not.toBeInTheDocument();
            expect(getName()).toHaveValue('Lead intake 2');
        });

        it('allows republishing again when the changed details are restored', async () => {
            renderDialog();

            const republishButton = await findButton('Republish');

            await userEvent.type(getName(), '2');

            expect(republishButton).toBeDisabled();

            await userEvent.type(getName(), '{Backspace}');

            await waitFor(() => expect(republishButton).toBeEnabled());
        });

        it('keeps Save details and Unpublish when the source can no longer be published', async () => {
            publishRefusalReason = NOT_PUBLISHED_REASON;
            template!.republishable = false;
            template!.sourceLastPublishedVersion = null;

            renderDialog();

            expect(await screen.findByText(NOT_PUBLISHED_REASON)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Republish'})).toBeDisabled();
            expect(screen.getByRole('button', {name: 'Unpublish'})).toBeEnabled();
            expect(screen.queryByText(/has been published since/)).not.toBeInTheDocument();

            await userEvent.type(getName(), ' 2');

            expect(screen.getByRole('button', {name: 'Save details'})).toBeEnabled();
            expect(screen.getByRole('button', {name: 'Republish'})).toHaveAccessibleDescription(NOT_PUBLISHED_REASON);
        });

        it('disables Republish on a refusal even if the template counts as republishable', async () => {
            publishRefusalReason = 'This project contains code workflows whose source cannot be included in a template';

            renderDialog({type: OrganizationTemplateType.Project});

            expect(await screen.findByText(publishRefusalReason)).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Republish'})).toBeDisabled();
        });

        it('unpublishes only after a confirmation and offers Publish again', async () => {
            renderDialog();

            await userEvent.click(await findButton('Unpublish'));
            await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', {name: 'Cancel'}));

            await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());

            expect(getRequests('unpublishOrganizationTemplate')).toHaveLength(0);
            expect(onClose).not.toHaveBeenCalled();

            await userEvent.click(await findButton('Unpublish'));
            await userEvent.click(
                within(await screen.findByRole('alertdialog')).getByRole('button', {name: 'Unpublish'})
            );

            expect(await findButton('Publish')).toBeInTheDocument();
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            expect(getRequests('unpublishOrganizationTemplate')[0].variables).toEqual({uuid: 'template-uuid'});
        });

        it('shows the current state after an action fails because someone else unpublished the template', async () => {
            failingOperations.add('republishOrganizationTemplate');

            renderDialog();

            const republishButton = await findButton('Republish');

            await waitFor(() => expect(republishButton).toBeEnabled());

            template = null;

            await userEvent.click(republishButton);

            expect(await findButton('Publish')).toBeInTheDocument();
        });

        it.each([
            {buttonName: 'Republish', operation: 'republishOrganizationTemplate'},
            {buttonName: 'Save details', operation: 'updateOrganizationTemplate'},
            {buttonName: 'Unpublish', operation: 'unpublishOrganizationTemplate'},
        ])(
            'refreshes the gallery and the pages of this template after $buttonName',
            async ({buttonName, operation}) => {
                const affectedQueryKeys = [
                    ['organizationTemplates', {type: OrganizationTemplateType.Workflow}],
                    ['organizationTemplate', {uuid: 'template-uuid'}],
                    ['projectTemplate', {id: 'template-uuid', source: TemplateSource.Organization}],
                    ['workflowTemplate', {id: 'template-uuid', source: TemplateSource.Organization}],
                ];
                const otherQueryKeys = [
                    ['projectTemplate', {id: 'other-uuid', source: TemplateSource.Organization}],
                    ['workflowTemplate', {id: 'template-uuid', source: TemplateSource.Prebuilt}],
                ];

                for (const queryKey of [...affectedQueryKeys, ...otherQueryKeys]) {
                    queryClient.setQueryData(queryKey, {});
                }

                renderDialog();

                const button = await findButton(buttonName);

                if (buttonName === 'Save details') {
                    await userEvent.type(getName(), ' 2');
                }

                await waitFor(() => expect(button).toBeEnabled());
                await userEvent.click(button);

                if (buttonName === 'Unpublish') {
                    await userEvent.click(
                        within(await screen.findByRole('alertdialog')).getByRole('button', {name: 'Unpublish'})
                    );
                }

                await waitFor(() => expect(getRequests(operation)).toHaveLength(1));
                await waitFor(() => {
                    for (const queryKey of affectedQueryKeys) {
                        expect(queryClient.getQueryState(queryKey)?.isInvalidated).toBe(true);
                    }
                });

                for (const queryKey of otherQueryKeys) {
                    expect(queryClient.getQueryState(queryKey)?.isInvalidated).toBe(false);
                }
            }
        );
    });
});
