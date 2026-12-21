import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {ReactElement, ReactNode, cloneElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubChatComposer from '../AiHubChatComposer';

const {aiSkills, composerTextRef, currentChatKindRef, onTranscriptRef, sendMock, setTextMock} = vi.hoisted(() => ({
    aiSkills: [
        {description: 'Handle refund requests', id: 'skill-1', name: 'Refunds'},
        {description: null, id: 'skill-2', name: 'Triage'},
        {description: 'Review a refund policy', id: 'skill-3', name: 'Policy Review'},
    ],
    composerTextRef: {current: ''},
    currentChatKindRef: {current: 'STANDARD' as 'STANDARD' | 'WORKFLOW_CHAT'},
    onTranscriptRef: {current: undefined as ((text: string) => void) | undefined},
    sendMock: vi.fn(),
    setTextMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: {
        error: vi.fn(),
    },
}));

vi.mock('@assistant-ui/react', () => ({
    ComposerPrimitive: {
        Cancel: ({children}: {children: ReactElement<{onClick?: () => void}>}) => cloneElement(children),
        Input: (props: Record<string, unknown>) => <textarea {...props} />,
        Root: ({children, onSubmit}: {children: ReactNode; onSubmit?: (event: unknown) => void}) => (
            <form data-testid="composer-root" onSubmit={onSubmit}>
                {children}
            </form>
        ),
        Send: ({children}: {children: ReactNode}) => <>{children}</>,
    },
    useAui: () => ({
        composer: {
            getState: () => ({text: composerTextRef.current}),
            send: sendMock,
            setText: setTextMock,
        },
        thread: {cancelRun: vi.fn()},
    }),
}));

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: ({trigger}: {trigger: ReactNode}) => <div data-testid="resource-picker-menu">{trigger}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({
    default: () => ({id: 7, kind: currentChatKindRef.current}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubChatArtifactsByAiHubChatQuery: () => ({data: undefined}),
    useAiSkillsQuery: () => ({data: {aiSkills}, isLoading: false}),
}));

vi.mock('@/ee/pages/automation/ai-hub/composer/hooks/usePushToTalk', () => ({
    usePushToTalk: ({onTranscript}: {onTranscript: (text: string) => void}) => {
        onTranscriptRef.current = onTranscript;

        return {
            isRecording: false,
            isStarting: false,
            isTranscribing: false,
            start: vi.fn(),
            stop: vi.fn(),
        };
    },
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number | undefined}) => unknown) =>
        selector({currentWorkspaceId: 3}),
}));

const renderComposer = () =>
    render(
        <TooltipProvider>
            <AiHubChatComposer />
        </TooltipProvider>
    );

const getInput = () => screen.getByRole('textbox', {name: 'Message input'}) as HTMLTextAreaElement;

const typeText = (value: string, caret = value.length) => {
    const input = getInput();

    fireEvent.change(input, {target: {value}});

    input.setSelectionRange(caret, caret);

    fireEvent.select(input);
};

const getOptionNames = () => screen.getAllByRole('option').map((option) => option.textContent);

const pickSkill = (skill: {id: string; name: string}) => {
    act(() => {
        aiHubComposerStore.getState().addSelectedSkill(skill);
    });
};

describe('AiHubChatComposer skills', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        composerTextRef.current = '';
        currentChatKindRef.current = 'STANDARD';

        aiHubStore.setState({chatId: 'thread-7', messages: [], mode: MODE.BUILD});
        aiHubChatsStore.setState({currentChatId: 7});
        aiHubRunStateStore.setState({runIdByChat: {}, runningByChat: {}});
        aiHubComposerStore.setState({
            resourcePickerOpen: false,
            selectedSkills: [],
            skillQuery: null,
        });
        aiHubTabsStore.getState().reset();
    });

    describe('the / menu', () => {
        it("keeps '/' in the message box and opens the Skills menu above it", () => {
            renderComposer();

            expect(fireEvent.keyDown(getInput(), {key: '/'})).toBe(true);

            typeText('/');

            expect(screen.getByText('Skills')).toBeInTheDocument();
            expect(getOptionNames()).toEqual(['Refunds', 'Triage', 'Policy Review']);
            expect(screen.queryByPlaceholderText('Search skills...')).toBeNull();
            expect(getInput()).toHaveFocus();
        });

        it('filters skills by the text typed after / without regard to case', () => {
            renderComposer();

            typeText('/REV');

            expect(getOptionNames()).toEqual(['Policy Review']);
        });

        it('shows No matching skills when nothing matches', () => {
            renderComposer();

            typeText('/zzz');

            expect(screen.queryAllByRole('option')).toHaveLength(0);
            expect(screen.getByText('No matching skills')).toBeInTheDocument();
        });

        it("leaves '/' inside a word as ordinary text", () => {
            renderComposer();

            typeText('and/');

            expect(screen.queryByRole('listbox')).toBeNull();
            expect(aiHubComposerStore.getState().skillQuery).toBeNull();
        });

        it('opens after a space later in the text', () => {
            renderComposer();

            typeText('please /tri');

            expect(getOptionNames()).toEqual(['Triage']);
        });

        it('does not open in a workflow chat', () => {
            currentChatKindRef.current = 'WORKFLOW_CHAT';

            renderComposer();

            typeText('/');

            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('closes when a space is typed after the query', () => {
            renderComposer();

            typeText('/ref');
            typeText('/ref ');

            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it("closes when the '/' is deleted", () => {
            renderComposer();

            typeText('/');
            typeText('');

            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('closes when the caret moves out of the token', () => {
            renderComposer();

            typeText('hello /ref');
            typeText('hello /ref', 2);

            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('shows no description when the menu opens', () => {
            renderComposer();

            typeText('/');

            expect(screen.getAllByRole('option')[0]).toHaveAttribute('aria-selected', 'true');
            expect(screen.queryByRole('tooltip')).toBeNull();
        });

        it('shows the description of a row the pointer moves over and hides it when the pointer leaves', () => {
            renderComposer();

            typeText('/');

            fireEvent.mouseMove(screen.getByRole('option', {name: 'Policy Review'}));

            expect(screen.getByRole('tooltip')).toHaveTextContent('Review a refund policy');
            expect(screen.queryByText('Handle refund requests')).toBeNull();

            fireEvent.mouseLeave(screen.getByRole('listbox'));

            expect(screen.queryByRole('tooltip')).toBeNull();
        });

        it("shows only the active row's description after the arrow keys move", () => {
            renderComposer();

            typeText('/');

            fireEvent.keyDown(getInput(), {key: 'ArrowDown'});

            expect(screen.queryByRole('tooltip')).toBeNull();

            fireEvent.keyDown(getInput(), {key: 'ArrowDown'});

            expect(screen.getByRole('tooltip')).toHaveTextContent('Review a refund policy');
            expect(screen.queryByText('Handle refund requests')).toBeNull();

            fireEvent.mouseLeave(screen.getByRole('listbox'));

            expect(screen.getByRole('tooltip')).toHaveTextContent('Review a refund policy');
        });

        it('hides the description when more is typed after /', () => {
            renderComposer();

            typeText('/');

            fireEvent.keyDown(getInput(), {key: 'ArrowUp'});

            expect(screen.getByRole('tooltip')).toHaveTextContent('Review a refund policy');

            typeText('/r');

            expect(screen.queryByRole('tooltip')).toBeNull();
        });

        it('moves the highlight with the arrow keys', () => {
            renderComposer();

            typeText('/');

            const options = () => screen.getAllByRole('option');

            expect(options()[0]).toHaveAttribute('aria-selected', 'true');

            fireEvent.keyDown(getInput(), {key: 'ArrowDown'});

            expect(options()[1]).toHaveAttribute('aria-selected', 'true');

            fireEvent.keyDown(getInput(), {key: 'ArrowUp'});
            fireEvent.keyDown(getInput(), {key: 'ArrowUp'});

            expect(options()[2]).toHaveAttribute('aria-selected', 'true');
        });

        it('picks the highlighted skill on Enter without sending the message', () => {
            renderComposer();

            typeText('/');

            fireEvent.keyDown(getInput(), {key: 'ArrowDown'});

            expect(fireEvent.keyDown(getInput(), {key: 'Enter'})).toBe(false);
            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 'skill-2', name: 'Triage'}]);
            expect(setTextMock).toHaveBeenCalledWith('');
            expect(sendMock).not.toHaveBeenCalled();
            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('picks the highlighted skill on Tab', () => {
            renderComposer();

            typeText('/tri');

            expect(fireEvent.keyDown(getInput(), {key: 'Tab'})).toBe(false);
            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 'skill-2', name: 'Triage'}]);
        });

        it('picks a skill on click', () => {
            renderComposer();

            typeText('/');

            fireEvent.click(screen.getByRole('option', {name: /Refunds/}));

            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 'skill-1', name: 'Refunds'}]);
            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('removes only the /query token and keeps the rest of the text', () => {
            renderComposer();

            typeText('fix /ref order 4', 8);

            fireEvent.keyDown(getInput(), {key: 'Enter'});

            expect(setTextMock).toHaveBeenCalledWith('fix order 4');
        });

        it('closes on Escape and leaves the text as it is', () => {
            renderComposer();

            typeText('/ref');

            fireEvent.keyDown(getInput(), {key: 'Escape'});

            expect(screen.queryByRole('listbox')).toBeNull();
            expect(setTextMock).not.toHaveBeenCalled();
            expect(aiHubComposerStore.getState().selectedSkills).toEqual([]);
        });

        it('stays closed while the dismissed token is typed on', () => {
            renderComposer();

            typeText('/re');

            fireEvent.keyDown(getInput(), {key: 'Escape'});

            typeText('/ref');

            expect(screen.queryByRole('listbox')).toBeNull();

            typeText('/ref /');

            expect(screen.getByRole('listbox')).toBeInTheDocument();
        });

        it('closes on Enter without sending when no skill matches', () => {
            renderComposer();

            typeText('/zzz');

            expect(fireEvent.keyDown(getInput(), {key: 'Enter'})).toBe(false);
            expect(screen.queryByRole('listbox')).toBeNull();
            expect(aiHubComposerStore.getState().selectedSkills).toEqual([]);

            expect(fireEvent.keyDown(getInput(), {key: 'Enter'})).toBe(true);
        });

        it('closes when the message is sent with the menu open', () => {
            renderComposer();

            typeText('/re');

            fireEvent.submit(screen.getByTestId('composer-root'));

            expect(screen.queryByRole('listbox')).toBeNull();
            expect(aiHubComposerStore.getState().skillQuery).toBeNull();
        });

        it('closes when a voice transcript replaces the text', () => {
            renderComposer();

            typeText('/re');

            act(() => {
                onTranscriptRef.current?.('hello');
            });

            expect(screen.queryByRole('listbox')).toBeNull();
        });

        it('does not pick a skill on Enter while composing text with an IME', () => {
            renderComposer();

            typeText('/');

            fireEvent.keyDown(getInput(), {isComposing: true, key: 'Enter'});

            expect(aiHubComposerStore.getState().selectedSkills).toEqual([]);
            expect(screen.getByRole('listbox')).toBeInTheDocument();
        });

        it('lets Enter through when the menu is closed', () => {
            renderComposer();

            typeText('hello');

            expect(fireEvent.keyDown(getInput(), {key: 'Enter'})).toBe(true);
        });

        it('has no Add skills button', () => {
            renderComposer();

            expect(screen.queryByRole('button', {name: 'Add skills'})).toBeNull();
        });
    });

    describe('picked skills', () => {
        it('shows each picked skill inline as /name instead of a badge', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});
            pickSkill({id: 'skill-2', name: 'Triage'});

            expect(screen.getByLabelText('Skill Refunds')).toHaveTextContent('/Refunds');
            expect(screen.getByLabelText('Skill Triage')).toHaveTextContent('/Triage');
            expect(screen.queryByTestId('reference-chips')).toBeNull();
            expect(screen.queryByRole('button', {name: 'Remove Refunds'})).toBeNull();
        });

        it('asks for optional instructions once a skill is picked', () => {
            renderComposer();

            expect(getInput()).toHaveAttribute('placeholder', 'Send a message...');

            pickSkill({id: 'skill-1', name: 'Refunds'});

            expect(getInput()).toHaveAttribute('placeholder', 'Add instructions (optional)');
        });

        it('removes the last picked skill on Backspace at the start of the box', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});
            pickSkill({id: 'skill-2', name: 'Triage'});

            typeText('', 0);

            expect(fireEvent.keyDown(getInput(), {key: 'Backspace'})).toBe(false);
            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 'skill-1', name: 'Refunds'}]);
        });

        it('leaves the skills alone on Backspace while composing text with an IME', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});

            typeText('', 0);

            fireEvent.keyDown(getInput(), {isComposing: true, key: 'Backspace'});

            expect(aiHubComposerStore.getState().selectedSkills).toHaveLength(1);
        });

        it('leaves the skills alone on Backspace inside the text', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});

            typeText('abc', 2);

            expect(fireEvent.keyDown(getInput(), {key: 'Backspace'})).toBe(true);
            expect(aiHubComposerStore.getState().selectedSkills).toHaveLength(1);
        });

        it('enables send with an empty box when a skill is picked', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});

            expect(screen.getByRole('button', {name: 'Send message'})).toBeEnabled();
        });

        it('sends the skill-only text from the send button when the box is empty', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});

            fireEvent.click(screen.getByRole('button', {name: 'Send message'}));

            expect(setTextMock).toHaveBeenCalledWith('Use the selected skill.');
            expect(sendMock).toHaveBeenCalledTimes(1);
        });

        it('sends the plural skill-only text on submit when several skills are picked', () => {
            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});
            pickSkill({id: 'skill-2', name: 'Triage'});

            fireEvent.submit(screen.getByTestId('composer-root'));

            expect(setTextMock).toHaveBeenCalledWith('Use the selected skills.');
            expect(sendMock).toHaveBeenCalledTimes(1);
        });

        it('leaves typed text alone when sending with a skill', () => {
            composerTextRef.current = 'refund order 4';

            renderComposer();

            pickSkill({id: 'skill-1', name: 'Refunds'});

            fireEvent.submit(screen.getByTestId('composer-root'));

            expect(setTextMock).not.toHaveBeenCalled();
            expect(sendMock).not.toHaveBeenCalled();
        });

        it('does not intercept an empty submit when no skill is picked', () => {
            renderComposer();

            fireEvent.submit(screen.getByTestId('composer-root'));

            expect(setTextMock).not.toHaveBeenCalled();
            expect(sendMock).not.toHaveBeenCalled();
        });
    });
});
