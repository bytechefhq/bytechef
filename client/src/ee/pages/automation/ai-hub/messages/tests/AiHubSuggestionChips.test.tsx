import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {AI_HUB_SUGGESTIONS} from '@/ee/pages/automation/ai-hub/messages/aiHubSuggestions';
import {AppendMessage, AssistantRuntimeProvider, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubSuggestionChips from '../AiHubSuggestionChips';

const Harness = ({onNew}: {onNew: (message: AppendMessage) => Promise<void>}) => {
    const runtime = useExternalStoreRuntime({
        convertMessage: (message: ThreadMessageLike) => message,
        isRunning: false,
        messages: [],
        onNew,
        suggestions: AI_HUB_SUGGESTIONS,
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <AiHubSuggestionChips />
        </AssistantRuntimeProvider>
    );
};

describe('AiHubSuggestionChips', () => {
    beforeEach(() => {
        aiHubComposerStore.setState({attachmentUploading: false});
    });

    it('renders every runtime suggestion as a chip', () => {
        render(<Harness onNew={vi.fn()} />);

        for (const suggestion of AI_HUB_SUGGESTIONS) {
            expect(screen.getByRole('button', {name: suggestion.prompt})).toBeInTheDocument();
        }
    });

    it('sends the suggestion prompt when its chip is clicked', async () => {
        const onNew = vi.fn().mockResolvedValue(undefined);

        render(<Harness onNew={onNew} />);

        await userEvent.click(screen.getByRole('button', {name: AI_HUB_SUGGESTIONS[0].prompt}));

        await waitFor(() => {
            expect(onNew).toHaveBeenCalledWith(
                expect.objectContaining({
                    content: [{text: AI_HUB_SUGGESTIONS[0].prompt, type: 'text'}],
                    role: 'user',
                })
            );
        });
    });

    it('waits for a running file upload before a chip can send', async () => {
        const onNew = vi.fn().mockResolvedValue(undefined);

        aiHubComposerStore.setState({attachmentUploading: true});

        render(<Harness onNew={onNew} />);

        const chip = screen.getByRole('button', {name: AI_HUB_SUGGESTIONS[0].prompt});

        expect(chip).toBeDisabled();

        await userEvent.click(chip);

        expect(onNew).not.toHaveBeenCalled();
    });
});
