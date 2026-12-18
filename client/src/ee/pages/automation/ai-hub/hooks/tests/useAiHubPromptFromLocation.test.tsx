import {renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useAiHubPromptFromLocation from '../useAiHubPromptFromLocation';

const hoisted = vi.hoisted(() => ({setText: vi.fn()}));

vi.mock('@assistant-ui/react', () => ({
    useAui: () => ({composer: {setText: hoisted.setText}}),
}));

const renderWithLocationState = (state: unknown) =>
    renderHook(
        () => {
            useAiHubPromptFromLocation();

            return useLocation();
        },
        {
            wrapper: ({children}: {children: ReactNode}) => (
                <MemoryRouter initialEntries={[{pathname: '/automation/ai-hub', state}]}>{children}</MemoryRouter>
            ),
        }
    );

describe('useAiHubPromptFromLocation', () => {
    beforeEach(() => {
        hoisted.setText.mockReset();
    });

    it('puts the prompt in the composer and drops it from the history entry', async () => {
        const {result} = renderWithLocationState({aiHubPrompt: 'Build a workflow'});

        expect(hoisted.setText).toHaveBeenCalledWith('Build a workflow');

        await waitFor(() => {
            expect(result.current.state).toBeNull();
        });

        expect(result.current.pathname).toBe('/automation/ai-hub');
    });

    it('leaves the composer alone when no prompt was passed', () => {
        renderWithLocationState(null);

        expect(hoisted.setText).not.toHaveBeenCalled();
    });
});
