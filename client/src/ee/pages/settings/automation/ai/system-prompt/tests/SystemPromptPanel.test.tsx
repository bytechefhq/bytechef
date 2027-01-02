import SystemPromptPanel from '@/ee/pages/settings/automation/ai/system-prompt/SystemPromptPanel';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {act, fireEvent, render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    prompts: {} as Record<string, string | undefined>,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useUpdateWorkspaceSystemPromptMutation: () => ({isPending: false, mutate: hoisted.mutate}),
    useWorkspaceSystemPromptQuery: ({workspaceId}: {workspaceId: string}) => {
        const prompt = hoisted.prompts[workspaceId];

        return {
            data: {workspaceSystemPrompt: prompt === undefined ? null : {prompt, workspaceId}},
            error: null,
            isLoading: false,
        };
    },
}));

const getTextbox = () => screen.getByRole('textbox', {name: 'System prompt'});
const getSaveButton = () => screen.getByRole('button', {name: 'Save'});

beforeEach(() => {
    hoisted.mutate.mockReset();
    hoisted.prompts = {'7': 'Always answer in German.'};

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

describe('SystemPromptPanel', () => {
    it('saves the changed text without the spaces around it', async () => {
        render(<SystemPromptPanel />);

        expect(getTextbox()).toHaveValue('Always answer in German.');
        expect(getSaveButton()).toBeDisabled();

        fireEvent.change(getTextbox(), {target: {value: '  Be brief.  '}});

        await userEvent.click(getSaveButton());

        expect(hoisted.mutate).toHaveBeenCalledWith({input: {prompt: 'Be brief.', workspaceId: '7'}});
    });

    it('saves an empty text to remove the prompt', async () => {
        render(<SystemPromptPanel />);

        await userEvent.clear(getTextbox());
        await userEvent.click(getSaveButton());

        expect(hoisted.mutate).toHaveBeenCalledWith({input: {prompt: '', workspaceId: '7'}});
    });

    it('does not save a text over the limit', () => {
        render(<SystemPromptPanel />);

        fireEvent.change(getTextbox(), {target: {value: 'a'.repeat(4001)}});

        expect(screen.getByText('4001 / 4000 characters')).toBeInTheDocument();
        expect(getTextbox()).toBeInvalid();
        expect(getSaveButton()).toBeDisabled();
    });

    it('restores the saved text on cancel', async () => {
        render(<SystemPromptPanel />);

        await userEvent.type(getTextbox(), ' Be brief.');
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(getTextbox()).toHaveValue('Always answer in German.');
    });

    it('keeps unsaved text when the saved one is loaded again', async () => {
        const {rerender} = render(<SystemPromptPanel />);

        await userEvent.type(getTextbox(), ' Be brief.');

        hoisted.prompts = {'7': 'Changed by another admin.'};

        rerender(<SystemPromptPanel />);

        expect(getTextbox()).toHaveValue('Always answer in German. Be brief.');
    });

    it('shows the text of the workspace the user switches to', async () => {
        render(<SystemPromptPanel />);

        await userEvent.type(getTextbox(), ' Be brief.');

        act(() => useWorkspaceStore.setState({currentWorkspaceId: 8}));

        await waitFor(() => expect(getTextbox()).toHaveValue(''));
    });
});
