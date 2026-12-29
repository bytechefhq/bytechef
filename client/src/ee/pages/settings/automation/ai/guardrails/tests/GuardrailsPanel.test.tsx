import GuardrailsPanel from '@/ee/pages/settings/automation/ai/guardrails/GuardrailsPanel';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {WorkspaceGuardrailsBlockingMode, type WorkspaceGuardrailsSettings} from '@/shared/middleware/graphql';
import {act, fireEvent, render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    settings: {} as Record<string, unknown>,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useUpdateWorkspaceGuardrailsSettingsMutation: () => ({isPending: false, mutate: hoisted.mutate}),
    useWorkspaceGuardrailsSettingsQuery: ({workspaceId}: {workspaceId: string}) => ({
        data: {workspaceGuardrailsSettings: hoisted.settings[workspaceId] ?? null},
        error: null,
        isLoading: false,
    }),
}));

const SETTINGS: WorkspaceGuardrailsSettings = {
    blockedTerms: ['falcon'],
    blockingMode: WorkspaceGuardrailsBlockingMode.RedactAndContinue,
    redactPii: true,
    redactSecrets: false,
    scanResponses: false,
};

const getPersonalDataSwitch = () => screen.getByRole('switch', {name: 'Hide personal data'});
const getSaveButton = () => screen.getByRole('button', {name: 'Save'});
const getTermsTextbox = () => screen.getByRole('textbox', {name: 'Blocked terms'});

beforeEach(() => {
    hoisted.mutate.mockReset();
    hoisted.settings = {'7': SETTINGS};

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

describe('GuardrailsPanel', () => {
    it('starts with everything off in a workspace without settings', async () => {
        hoisted.settings = {};

        render(<GuardrailsPanel />);

        screen.getAllByRole('switch').forEach((switchElement) => expect(switchElement).not.toBeChecked());

        expect(getTermsTextbox()).toHaveValue('');
        expect(screen.queryByRole('radiogroup')).not.toBeInTheDocument();
        expect(getSaveButton()).toBeDisabled();

        await userEvent.click(getPersonalDataSwitch());
        await userEvent.click(getSaveButton());

        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {
                blockedTerms: [],
                blockingMode: WorkspaceGuardrailsBlockingMode.Block,
                redactPii: true,
                redactSecrets: false,
                scanResponses: false,
                workspaceId: '7',
            },
        });
    });

    it('saves the changed settings with one term per line', async () => {
        render(<GuardrailsPanel />);

        fireEvent.change(getTermsTextbox(), {target: {value: ' falcon \n\nproject x\nfalcon'}});

        await userEvent.click(screen.getByRole('switch', {name: 'Hide secrets'}));
        await userEvent.click(screen.getByRole('radio', {name: 'Stop the run'}));
        await userEvent.click(getSaveButton());

        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {
                blockedTerms: ['falcon', 'project x'],
                blockingMode: WorkspaceGuardrailsBlockingMode.Block,
                redactPii: true,
                redactSecrets: true,
                scanResponses: false,
                workspaceId: '7',
            },
        });
    });

    it.each([
        ['a term that is too long', 'a'.repeat(201), 'A term can have at most 200 characters.'],
        [
            'too many terms',
            Array.from({length: 201}, (_, index) => `term ${index}`).join('\n'),
            'Enter at most 200 terms.',
        ],
    ])('does not save %s', (_, text, message) => {
        render(<GuardrailsPanel />);

        fireEvent.change(getTermsTextbox(), {target: {value: text}});

        expect(screen.getByText(message)).toBeInTheDocument();
        expect(getTermsTextbox()).toBeInvalid();
        expect(getSaveButton()).toBeDisabled();
    });

    it('restores the saved settings on cancel', async () => {
        render(<GuardrailsPanel />);

        await userEvent.click(getPersonalDataSwitch());
        await userEvent.type(getTermsTextbox(), ' x');
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(getPersonalDataSwitch()).toBeChecked();
        expect(getTermsTextbox()).toHaveValue('falcon');
        expect(getSaveButton()).toBeDisabled();
    });

    it('shows the settings of the workspace the user switches to', async () => {
        render(<GuardrailsPanel />);

        await userEvent.click(screen.getByRole('switch', {name: 'Hide secrets'}));

        act(() => useWorkspaceStore.setState({currentWorkspaceId: 8}));

        await waitFor(() => expect(getPersonalDataSwitch()).not.toBeChecked());

        expect(screen.getByRole('switch', {name: 'Hide secrets'})).not.toBeChecked();
    });
});
