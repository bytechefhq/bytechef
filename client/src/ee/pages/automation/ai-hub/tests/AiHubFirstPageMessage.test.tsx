import AiHubFirstPageMessage from '@/ee/pages/automation/ai-hub/AiHubFirstPageMessage';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {DEVELOPMENT_ENVIRONMENT, PRODUCTION_ENVIRONMENT} from '@/shared/constants';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {toast} from 'sonner';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('sonner', () => ({toast: {info: vi.fn(), success: vi.fn()}}));

describe('AiHubFirstPageMessage', () => {
    beforeEach(() => {
        vi.mocked(toast.info).mockClear();
        vi.mocked(toast.success).mockClear();

        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        useAiHubSettingsStore.setState({firstPage: false, firstPageMessageDismissed: false});
    });

    it('makes the AI Hub the first page and can undo it', async () => {
        render(<AiHubFirstPageMessage />);

        await userEvent.click(screen.getByRole('button', {name: 'Make it my first page'}));

        expect(useAiHubSettingsStore.getState().firstPage).toBe(true);
        expect(screen.queryByRole('region', {name: 'First page'})).not.toBeInTheDocument();

        const {action} = vi.mocked(toast.success).mock.calls[0][1] as unknown as {
            action: {label: string; onClick: () => void};
        };

        expect(action.label).toBe('Undo');

        act(() => action.onClick());

        expect(useAiHubSettingsStore.getState().firstPage).toBe(false);
        expect(screen.getByRole('region', {name: 'First page'})).toBeInTheDocument();
    });

    it('stays closed after it is dismissed and says where to set it later', async () => {
        const {unmount} = render(<AiHubFirstPageMessage />);

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        expect(toast.info).toHaveBeenCalledExactlyOnceWith('You can set this later in Your account → Appearance.');

        unmount();
        render(<AiHubFirstPageMessage />);

        expect(screen.queryByRole('region', {name: 'First page'})).not.toBeInTheDocument();
        expect(useAiHubSettingsStore.getState().firstPage).toBe(false);
    });

    it.each([
        [DEVELOPMENT_ENVIRONMENT, 'Open the AI Hub first instead of Projects.'],
        [PRODUCTION_ENVIRONMENT, 'Open the AI Hub first instead of Deployments.'],
    ])('names the page it replaces in environment %s', (currentEnvironmentId, text) => {
        environmentStore.setState({currentEnvironmentId});

        render(<AiHubFirstPageMessage />);

        expect(screen.getByText(text)).toBeInTheDocument();
    });
});
