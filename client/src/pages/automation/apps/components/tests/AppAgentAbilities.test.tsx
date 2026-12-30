import {EVERYONE_TEXT, toAgentAbilities, toAgentTool} from '@/pages/automation/apps/tests/appAgentFixtures';
import {
    AppAgentApproval,
    AppAgentBlock,
    AppAgentSource,
    AppAgentState,
    AppAgentToolKind,
} from '@/shared/middleware/graphql';
import {render, screen, within} from '@/shared/util/test-utils';
import {describe, expect, it} from 'vitest';

import AppAgentAbilities from '../AppAgentAbilities';

const TEXTS = [
    EVERYONE_TEXT,
    "In the preview the agent's tools act for real.",
    'The agent rules could not be read. Some tools may ask first or be blocked.',
    'These are the tools of the draft. The app gets them when the project is deployed.',
    'It may ask for an approval by itself.',
    'This agent does not remember earlier messages.',
    'In this app it keeps no notes between conversations and cannot change skills.',
];

const getAboutTexts = () => {
    const about = screen.queryByRole('list', {name: 'About the agent'});

    return about
        ? within(about)
              .getAllByRole('listitem')
              .map((item) => item.textContent)
        : [];
};

const getToolTexts = () =>
    within(screen.getByRole('list', {name: 'What the agent can do'}))
        .getAllByRole('listitem')
        .map((item) => item.textContent);

describe('AppAgentAbilities', () => {
    it('says that everyone who can open the app can use the tools, and nothing more for a plain agent', () => {
        render(<AppAgentAbilities abilities={toAgentAbilities()} />);

        expect(getToolTexts()).toEqual(['Slack: Send message']);
        expect(getAboutTexts()).toEqual([EVERYONE_TEXT]);
    });

    it.each([
        ['the preview', {}, true, TEXTS[1]],
        ['rules that could not be read', {rulesRead: false}, false, TEXTS[2]],
        ['an agent read from the draft', {source: AppAgentSource.Draft}, false, TEXTS[3]],
        ['an agent that may ask by itself', {mayAskByItself: true}, false, TEXTS[4]],
        ['an agent without chat memory', {chatMemory: false}, false, TEXTS[5]],
        ['an agent whose notes are off', {notesAndSkillChangesOff: true}, false, TEXTS[6]],
    ])('adds one sentence for %s', (_label, abilities, preview, text) => {
        render(<AppAgentAbilities abilities={toAgentAbilities(abilities)} preview={preview} />);

        expect(getAboutTexts()).toEqual([EVERYONE_TEXT, text]);
    });

    it.each([
        [AppAgentApproval.Asks, AppAgentBlock.Never, 'Slack: Send message (asks first)'],
        [AppAgentApproval.MayAsk, AppAgentBlock.Never, 'Slack: Send message (may ask first)'],
        [AppAgentApproval.None, AppAgentBlock.Always, 'Slack: Send message (blocked)'],
        [AppAgentApproval.None, AppAgentBlock.May, 'Slack: Send message (may be blocked)'],
        [AppAgentApproval.Asks, AppAgentBlock.Always, 'Slack: Send message (blocked)'],
        [AppAgentApproval.Asks, AppAgentBlock.May, 'Slack: Send message (asks first, may be blocked)'],
    ])('says what stands before a tool: approval %s, block %s', (approval, block, text) => {
        render(<AppAgentAbilities abilities={toAgentAbilities({tools: [toAgentTool({approval, block})]})} />);

        expect(getToolTexts()).toEqual([text]);
    });

    it('names MCP servers and puts the tools of a called agent under it', () => {
        const calledAgent = {kind: AppAgentToolKind.Agent, label: 'Refund agent'};

        render(
            <AppAgentAbilities
                abilities={toAgentAbilities({
                    tools: [
                        toAgentTool({kind: AppAgentToolKind.McpServer, label: 'Docs'}),
                        toAgentTool({...calledAgent, approval: AppAgentApproval.Asks}),
                        toAgentTool({depth: 1, label: 'Stripe: Refund', viaAgent: 'Refund agent'}),
                        toAgentTool({
                            depth: 1,
                            kind: AppAgentToolKind.Agent,
                            label: 'Audit agent',
                            viaAgent: 'Refund agent',
                        }),
                        toAgentTool({depth: 2, label: 'Sheets: Add row', viaAgent: 'Audit agent'}),
                        toAgentTool({kind: AppAgentToolKind.KnowledgeBase, label: 'Handbook'}),
                    ],
                })}
            />
        );

        const list = screen.getByRole('list', {name: 'What the agent can do'});

        expect(Array.from(list.children).map((item) => item.querySelector('bdi')?.textContent)).toEqual([
            'Tools of the MCP server Docs',
            'Through the agent Refund agent:',
            'Handbook',
        ]);

        const refundItem = list.children[1] as HTMLElement;

        expect(within(refundItem).getByText('(asks first)')).toBeInTheDocument();
        expect(within(refundItem).getByText('Stripe: Refund')).toBeInTheDocument();

        const auditItem = within(refundItem).getByText('Through the agent Audit agent:').closest('li')!;

        expect(within(auditItem).getByText('Sheets: Add row')).toBeInTheDocument();
        expect(within(auditItem).queryByText('Stripe: Refund')).not.toBeInTheDocument();
    });

    it('keeps the tools of two called agents with the same name apart', () => {
        const calledAgent = toAgentTool({kind: AppAgentToolKind.Agent, label: 'Helper'});

        render(
            <AppAgentAbilities
                abilities={toAgentAbilities({
                    tools: [
                        calledAgent,
                        toAgentTool({depth: 1, label: 'Stripe: Refund', viaAgent: 'Helper'}),
                        calledAgent,
                        toAgentTool({depth: 1, label: 'Sheets: Add row', viaAgent: 'Helper'}),
                    ],
                })}
            />
        );

        const [firstItem, secondItem] = Array.from(
            screen.getByRole('list', {name: 'What the agent can do'}).children
        ) as HTMLElement[];

        expect(within(firstItem).getByText('Stripe: Refund')).toBeInTheDocument();
        expect(within(firstItem).queryByText('Sheets: Add row')).not.toBeInTheDocument();
        expect(within(secondItem).getByText('Sheets: Add row')).toBeInTheDocument();
    });

    it.each([
        [AppAgentState.Hidden, 'You cannot see what this agent can do.'],
        [AppAgentState.Unavailable, 'This agent is not available.'],
        [AppAgentState.Unreadable, 'What this agent can do could not be loaded.'],
    ])('shows one sentence and no tool for an agent that is %s', (state, text) => {
        render(<AppAgentAbilities abilities={toAgentAbilities({chatMemory: false, state})} preview={true} />);

        expect(screen.getByText(text)).toBeInTheDocument();
        expect(screen.queryByRole('list')).not.toBeInTheDocument();
        TEXTS.forEach((missingText) => expect(screen.queryByText(missingText)).not.toBeInTheDocument());
    });

    it('says the same behind a called agent', () => {
        render(
            <AppAgentAbilities
                abilities={toAgentAbilities({
                    tools: [
                        toAgentTool({kind: AppAgentToolKind.Agent, label: 'First', state: AppAgentState.Hidden}),
                        toAgentTool({kind: AppAgentToolKind.Agent, label: 'Second', state: AppAgentState.Unavailable}),
                    ],
                })}
            />
        );

        expect(getToolTexts()).toEqual([
            'Through the agent First: You cannot see what this agent can do.',
            'Through the agent Second: This agent is not available.',
        ]);
    });

    it('says that an agent has no tools, and not who can use them', () => {
        render(<AppAgentAbilities abilities={toAgentAbilities({tools: []})} preview={true} />);

        expect(screen.getByText('This agent has no tools.')).toBeInTheDocument();
        expect(getAboutTexts()).toEqual([]);
    });
});
