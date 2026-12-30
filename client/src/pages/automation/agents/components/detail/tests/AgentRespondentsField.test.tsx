import {AiAgentRespondent, AiAgentRespondentPlace, AiAgentRespondentsProblem} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AgentRespondentsField from '../AgentRespondentsField';

interface SaveI {
    fail: () => Promise<void>;
    finish: () => Promise<void>;
    variables: {baseRespondents: unknown[]; id: string; respondents: unknown[]};
}

const hoisted = vi.hoisted(() => ({
    canEdit: true,
    finishAtOnce: true,
    invalidateAgentQueriesMock: vi.fn(),
    saves: [] as SaveI[],
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const {useMutation} = await import('@tanstack/react-query');

    return {
        AiAgentRespondentPlace: {
            Bytechef: 'BYTECHEF',
            Discord: 'DISCORD',
            MicrosoftTeamsBot: 'MICROSOFT_TEAMS_BOT',
            Slack: 'SLACK',
            Telegram: 'TELEGRAM',
            Whatsapp: 'WHATSAPP',
        },
        AiAgentRespondentsProblem: {NobodyCanAnswer: 'NOBODY_CAN_ANSWER', Unreadable: 'UNREADABLE'},
        useUpdateAiAgentRespondentsMutation: (options: object) =>
            useMutation({
                mutationFn: (variables: SaveI['variables']) =>
                    new Promise((resolve, reject) => {
                        hoisted.saves.push({
                            fail: () => act(async () => reject(new Error('Not allowed'))),
                            finish: () => act(async () => resolve(true)),
                            variables,
                        });

                        if (hoisted.finishAtOnce) {
                            resolve(true);
                        }
                    }),
                ...options,
            }),
    };
});

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({
    default: hoisted.invalidateAgentQueriesMock,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        scope === 'AGENT_EDIT' && hoisted.canEdit,
}));

const ana: AiAgentRespondent = {
    activeAccount: true,
    id: 'ana@example.com',
    name: 'Ana',
    place: AiAgentRespondentPlace.Bytechef,
};

const marko: AiAgentRespondent = {
    activeAccount: false,
    id: 'marko@example.com',
    name: null,
    place: AiAgentRespondentPlace.Bytechef,
};

const slackPerson: AiAgentRespondent = {
    activeAccount: null,
    id: 'U1',
    name: 'Petra',
    place: AiAgentRespondentPlace.Slack,
};

const wrapField = (respondents: AiAgentRespondent[], respondentsProblem?: AiAgentRespondentsProblem) => (
    <AgentRespondentsField agentId="agent-1" respondents={respondents} respondentsProblem={respondentsProblem} />
);

const renderField = (respondents: AiAgentRespondent[], respondentsProblem?: AiAgentRespondentsProblem) => {
    const queryClient = new QueryClient();

    const {rerender, unmount} = render(wrapField(respondents, respondentsProblem), {
        wrapper: ({children}) => <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>,
    });

    return {
        receive: (nextRespondents: AiAgentRespondent[], nextProblem?: AiAgentRespondentsProblem) =>
            rerender(wrapField(nextRespondents, nextProblem)),
        unmount,
    };
};

const getSentRespondents = () => hoisted.saves.map(({variables}) => variables.respondents);

const getBaseRespondents = () => hoisted.saves.map(({variables}) => variables.baseRespondents);

const saveFailedText = 'The last change could not be saved.';

const changeLostText = 'Your last change was not saved. The list shows what is saved now.';

const changedElsewhereText = 'Not saved. This person was changed or removed in the meantime.';

const anaEntry = {id: 'ana@example.com', name: 'Ana', place: 'BYTECHEF'};
const markoEntry = {id: 'marko@example.com', place: 'BYTECHEF'};

const unreadableText = "The saved list can't be used, so nobody can answer and the project can't be published.";

const unreadableEntriesText =
    "Entries that can't be read are not shown. Your next change here, or saving the list, removes them.";

const cannotPublishText = "The project can't be published until someone on this list can answer.";

beforeEach(() => {
    hoisted.canEdit = true;
    hoisted.finishAtOnce = true;
    hoisted.invalidateAgentQueriesMock.mockReset();
    hoisted.saves = [];
});

describe('AgentRespondentsField', () => {
    it('saves a complete row when the field loses focus', async () => {
        const user = userEvent.setup();

        renderField([]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 1'), 'ana@example.com');
        await user.tab();
        await user.type(screen.getByLabelText('Name of person 1'), 'Ana');

        await user.tab();

        expect(hoisted.saves).toHaveLength(0);

        await user.tab();

        expect(hoisted.saves.map(({variables}) => variables)).toEqual([
            {baseRespondents: [], id: 'agent-1', respondents: [anaEntry]},
        ]);
    });

    it('says where the emails end up', () => {
        renderField([]);

        expect(
            screen.getByText(/Exported files and shared project templates contain these emails\./)
        ).toBeInTheDocument();
    });

    it('refreshes the agent after a save', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(hoisted.invalidateAgentQueriesMock).toHaveBeenCalledTimes(1);
    });

    it('does not save a field that did not change', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByLabelText('Email of person 1'));
        await user.click(document.body);

        expect(hoisted.saves).toHaveLength(0);
    });

    it('does not save an incomplete row and says so', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));

        expect(screen.queryByText('Not saved yet. Enter an email.')).not.toBeInTheDocument();

        await user.type(screen.getByLabelText('Email of person 2'), 'marko');
        await user.click(document.body);

        expect(screen.getByText('Not saved yet. Enter an email.')).toBeInTheDocument();
        expect(hoisted.saves).toHaveLength(0);
    });

    it('keeps the saved person while their email is incomplete', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.clear(screen.getByLabelText('Email of person 1'));
        await user.click(document.body);

        expect(screen.getByText('Not saved yet. Enter an email. The previous entry stays in use.')).toBeInTheDocument();
        expect(hoisted.saves).toHaveLength(0);
    });

    it('does not save the same email twice, also in other letters', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 2'), 'ANA@example.com');
        await user.click(document.body);

        expect(screen.getByText('Not saved. This person is already in the list.')).toBeInTheDocument();
        expect(hoisted.saves).toHaveLength(0);
    });

    it('removes the last person and sends an empty list', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(getSentRespondents()).toEqual([[]]);
        expect(screen.queryByLabelText('Email of person 1')).not.toBeInTheDocument();
    });

    it('keeps and sends a row of another place, without fields for it', async () => {
        const user = userEvent.setup();

        renderField([slackPerson]);

        expect(screen.getByText('Slack: Petra (U1)')).toBeInTheDocument();
        expect(screen.getByText('Can answer only in the conversation that started the run.')).toBeInTheDocument();
        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Remove person 1'})).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 2'), 'ana@example.com');
        await user.click(document.body);

        expect(getSentRespondents()).toEqual([
            [
                {id: 'U1', name: 'Petra', place: 'SLACK'},
                {id: 'ana@example.com', place: 'BYTECHEF'},
            ],
        ]);
    });

    it('marks an email that no active account uses', () => {
        renderField([ana, marko]);

        expect(screen.getAllByText('No active account uses this email.')).toHaveLength(1);
        expect(screen.queryByText(cannotPublishText)).not.toBeInTheDocument();
    });

    it('says that the project cannot be published when the server says so, also for people of another place', () => {
        const {receive} = renderField([marko, slackPerson], AiAgentRespondentsProblem.NobodyCanAnswer);

        expect(screen.getByText(cannotPublishText)).toBeInTheDocument();

        receive([marko, slackPerson]);

        expect(screen.queryByText(cannotPublishText)).not.toBeInTheDocument();
    });

    it('shows an unreadable list and saves it again on request', async () => {
        const user = userEvent.setup();

        const {receive} = renderField([ana], AiAgentRespondentsProblem.Unreadable);

        expect(screen.getByText(unreadableText)).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Save this list'}));

        expect(getBaseRespondents()).toEqual([[anaEntry]]);
        expect(getSentRespondents()).toEqual([[anaEntry]]);

        receive([ana]);

        expect(screen.queryByText(unreadableText)).not.toBeInTheDocument();
    });

    it('lets a person drop an unreadable list without anybody in it', async () => {
        const user = userEvent.setup();

        renderField([], AiAgentRespondentsProblem.Unreadable);

        await user.click(screen.getByRole('button', {name: 'Let anyone answer'}));

        expect(getSentRespondents()).toEqual([[]]);
    });

    it('marks a saved ByteChef person without an email', () => {
        renderField([{...marko, id: 'marko'}], AiAgentRespondentsProblem.Unreadable);

        expect(screen.getByText('Enter an email.')).toBeInTheDocument();
    });

    it('takes every email the editor takes, but no formula', async () => {
        const user = userEvent.setup();

        renderField([]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.click(screen.getByLabelText('Email of person 1'));
        await user.paste('${person}@example.com');
        await user.click(document.body);

        expect(screen.getByText('Not saved yet. Enter an email.')).toBeInTheDocument();
        expect(hoisted.saves).toHaveLength(0);

        await user.clear(screen.getByLabelText('Email of person 1'));
        await user.type(screen.getByLabelText('Email of person 1'), 'jürgen@example.com');
        await user.click(document.body);

        expect(getSentRespondents()).toEqual([[{id: 'jürgen@example.com', place: 'BYTECHEF'}]]);
    });

    it('keeps a saved person when another row becomes the same person', async () => {
        const user = userEvent.setup();

        renderField([ana, marko]);

        await user.clear(screen.getByLabelText('Email of person 1'));
        await user.type(screen.getByLabelText('Email of person 1'), 'marko@example.com');
        await user.click(document.body);

        expect(
            screen.getByText('Not saved. This person is already in the list. The previous entry stays in use.')
        ).toBeInTheDocument();
        expect(hoisted.saves).toHaveLength(0);
    });

    it('says that a save failed and tries again with the typed text', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        renderField([]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 1'), 'ana@example.com');
        await user.click(document.body);

        expect(screen.queryByText(saveFailedText)).not.toBeInTheDocument();

        await hoisted.saves[0].fail();

        expect(screen.getByRole('alert')).toHaveTextContent(saveFailedText);
        expect(screen.getByLabelText('Email of person 1')).toHaveValue('ana@example.com');
        expect(hoisted.invalidateAgentQueriesMock).toHaveBeenCalledTimes(1);

        await user.click(screen.getByRole('button', {name: 'Try again'}));
        await hoisted.saves[1].finish();

        expect(getSentRespondents()[1]).toEqual([{id: 'ana@example.com', place: 'BYTECHEF'}]);
        expect(screen.queryByText(saveFailedText)).not.toBeInTheDocument();
    });

    it('says that removing failed and tries again', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));
        await hoisted.saves[0].fail();

        expect(screen.getByRole('alert')).toHaveTextContent(saveFailedText);

        await user.click(screen.getByRole('button', {name: 'Try again'}));

        expect(getSentRespondents()).toEqual([[], []]);
        expect(getBaseRespondents()).toEqual([[anaEntry], [anaEntry]]);
    });

    it('keeps the controls and the focus while saving and sends the newest list afterwards', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        renderField([ana]);

        await user.type(screen.getByLabelText('Name of person 1'), ' B');
        await user.click(screen.getByRole('button', {name: 'Add person'}));

        expect(hoisted.saves).toHaveLength(1);

        await user.type(screen.getByLabelText('Email of person 2'), 'marko@example.com');
        await user.tab();

        expect(screen.getByLabelText('Name of person 2')).toHaveFocus();

        await user.click(screen.getByLabelText('Name of person 1'));
        await user.type(screen.getByLabelText('Name of person 1'), 'C');

        expect(hoisted.saves).toHaveLength(1);

        await hoisted.saves[0].finish();

        const anaBEntry = {...anaEntry, name: 'Ana B'};

        expect(screen.getByLabelText('Name of person 1')).toHaveFocus();
        expect(screen.getByLabelText('Name of person 1')).toHaveValue('Ana BC');
        expect(getSentRespondents()).toEqual([[anaBEntry], [anaBEntry, markoEntry]]);
        expect(getBaseRespondents()).toEqual([[anaEntry], [anaBEntry]]);

        await hoisted.saves[1].finish();
        await user.click(document.body);

        expect(getSentRespondents()[2]).toEqual([{...anaEntry, name: 'Ana BC'}, markoEntry]);
        expect(getBaseRespondents()[2]).toEqual([anaBEntry, markoEntry]);
    });

    it('takes a click on remove while saving', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));
        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();

        await hoisted.saves[0].finish();

        expect(getSentRespondents()).toEqual([[markoEntry], []]);
    });

    it('sends the queued list after the tab was left', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        const {unmount} = renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));
        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        unmount();

        await hoisted.saves[0].finish();

        expect(getSentRespondents()).toEqual([[markoEntry], []]);
    });

    it('takes over a list that changed elsewhere and keeps the text being typed', async () => {
        const user = userEvent.setup();

        const {receive} = renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 3'), 'pet');

        receive([ana]);

        expect(screen.getByLabelText('Email of person 1')).toHaveValue('ana@example.com');
        expect(screen.getByLabelText('Email of person 2')).toHaveValue('pet');
        expect(screen.getByLabelText('Email of person 2')).toHaveFocus();

        await user.type(screen.getByLabelText('Email of person 2'), 'ra@example.com');
        await user.click(document.body);

        expect(getSentRespondents()).toEqual([[anaEntry, {id: 'petra@example.com', place: 'BYTECHEF'}]]);
        expect(getBaseRespondents()).toEqual([[anaEntry]]);
    });

    it('takes over a list that changed elsewhere while a save failed', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        const {receive} = renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 3'), 'petra@example.com');
        await user.click(document.body);

        receive([ana]);

        expect(screen.getByLabelText('Email of person 2')).toHaveValue('marko@example.com');

        await hoisted.saves[0].fail();

        expect(screen.getByRole('alert')).toHaveTextContent(saveFailedText);
        expect(screen.getByLabelText('Email of person 2')).toHaveValue('petra@example.com');
        expect(screen.queryByLabelText('Email of person 3')).not.toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Try again'}));

        expect(getSentRespondents()[1]).toEqual([anaEntry, {id: 'petra@example.com', place: 'BYTECHEF'}]);
        expect(getBaseRespondents()[1]).toEqual([anaEntry]);
    });

    it('takes over the current list when it became the first one again', async () => {
        const user = userEvent.setup();

        renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Remove person 2'}));

        hoisted.finishAtOnce = false;

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));
        await hoisted.saves[1].fail();

        expect(screen.getAllByRole('button', {name: /Remove person/})).toHaveLength(2);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(getBaseRespondents()[2]).toEqual([anaEntry, markoEntry]);
        expect(getSentRespondents()[2]).toEqual([markoEntry]);
    });

    it('takes over a list that arrives while a save succeeds', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        const {receive} = renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        receive([marko, slackPerson]);

        await hoisted.saves[0].finish();

        expect(screen.getByText('Slack: Petra (U1)')).toBeInTheDocument();
        expect(screen.getByLabelText('Email of person 1')).toHaveValue('marko@example.com');
    });

    it('shows the saved list once after a save whose answer got lost', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        const {receive} = renderField([]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 1'), 'marko@example.com');
        await user.click(document.body);
        await hoisted.saves[0].fail();

        receive([marko]);

        expect(screen.getAllByRole('button', {name: /Remove person/})).toHaveLength(1);
        expect(screen.queryByText(saveFailedText)).not.toBeInTheDocument();
    });

    it('takes over the current list after it was opened again from an old answer', () => {
        const {unmount} = renderField([ana, marko]);

        unmount();

        const {receive: receiveAgain} = renderField([ana, marko]);

        receiveAgain([ana]);

        expect(screen.queryByLabelText('Email of person 2')).not.toBeInTheDocument();
    });

    it('removes a changed row with one click', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.type(screen.getByLabelText('Name of person 1'), ' B');
        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(getSentRespondents()).toEqual([[]]);
    });

    it('keeps saying that a removal was refused after the person is back', async () => {
        const user = userEvent.setup();

        hoisted.finishAtOnce = false;

        const {receive} = renderField([ana, marko]);

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));
        await hoisted.saves[0].fail();

        receive([ana, marko, slackPerson]);

        expect(screen.getByLabelText('Email of person 1')).toHaveValue('ana@example.com');
        expect(screen.getByRole('alert')).toHaveTextContent(changeLostText);
        expect(screen.queryByRole('button', {name: 'Try again'})).not.toBeInTheDocument();

        await user.type(screen.getByLabelText('Name of person 1'), 'M');

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('keeps the text typed on a person who was removed elsewhere, but does not save it by itself', async () => {
        const user = userEvent.setup();

        const {receive} = renderField([ana, marko]);

        await user.type(screen.getByLabelText('Name of person 1'), ' Horvat');

        receive([marko]);

        expect(screen.getByLabelText('Name of person 2')).toHaveValue('Ana Horvat');
        expect(screen.getByLabelText('Name of person 2')).toHaveFocus();
        expect(screen.getByText(changedElsewhereText)).toBeInTheDocument();

        await user.type(screen.getByLabelText('Name of person 2'), 'ic');
        await user.click(screen.getByRole('button', {name: 'Add person'}));
        await user.type(screen.getByLabelText('Email of person 3'), 'petra@example.com');
        await user.click(document.body);

        expect(getSentRespondents()).toEqual([[markoEntry, {id: 'petra@example.com', place: 'BYTECHEF'}]]);
        expect(screen.getByText(changedElsewhereText)).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Add person 2 again'}));

        expect(getSentRespondents()[1]).toContainEqual({...anaEntry, name: 'Ana Horvatic'});
        expect(screen.queryByText(changedElsewhereText)).not.toBeInTheDocument();
    });

    it('keeps the text typed on a person who was changed elsewhere next to the saved one', async () => {
        const user = userEvent.setup();

        const {receive} = renderField([ana]);

        await user.type(screen.getByLabelText('Name of person 1'), ' Horvat');

        receive([{...ana, name: 'Ana Maric'}]);

        expect(screen.getByLabelText('Name of person 1')).toHaveValue('Ana Maric');
        expect(screen.getByLabelText('Name of person 2')).toHaveValue('Ana Horvat');

        await user.click(document.body);

        expect(hoisted.saves).toHaveLength(0);
    });

    it('moves the focus into the email of an added person', async () => {
        const user = userEvent.setup();

        renderField([ana]);

        await user.click(screen.getByRole('button', {name: 'Add person'}));

        expect(screen.getByLabelText('Email of person 2')).toHaveFocus();
    });

    it('moves the focus to a neighbour after a person was removed', async () => {
        const user = userEvent.setup();

        renderField([ana, marko, slackPerson]);

        await user.click(screen.getByRole('button', {name: 'Remove person 2'}));

        expect(screen.getByRole('button', {name: 'Remove person 2'})).toHaveFocus();

        await user.click(screen.getByRole('button', {name: 'Remove person 2'}));

        expect(screen.getByRole('button', {name: 'Remove person 1'})).toHaveFocus();

        await user.click(screen.getByRole('button', {name: 'Remove person 1'}));

        expect(screen.getByRole('button', {name: 'Add person'})).toHaveFocus();
    });

    it('shows the list without any way to change it to a person who may not edit the agent', () => {
        hoisted.canEdit = false;

        renderField([ana, slackPerson], AiAgentRespondentsProblem.Unreadable);

        expect(screen.getByLabelText('Email of person 1')).toHaveAttribute('readonly');
        expect(screen.getByLabelText('Name of person 1')).toHaveAttribute('readonly');
        expect(screen.getByText('Slack: Petra (U1)')).toBeInTheDocument();
        expect(screen.getByText(unreadableText)).toBeInTheDocument();
        expect(screen.queryByText(unreadableEntriesText)).not.toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it('says before a change that it removes the entries that cannot be read', () => {
        renderField([ana], AiAgentRespondentsProblem.Unreadable);

        expect(screen.getByText(unreadableEntriesText)).toBeInTheDocument();
    });
});
