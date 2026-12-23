import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import TranscriptDialog from '../TranscriptDialog';

const hoisted = vi.hoisted(() => ({
    state: {
        error: undefined as unknown,
        groupedTurns: [] as unknown[],
        isLoading: false,
        transcriptData: undefined as unknown,
    },
}));

vi.mock('@/pages/platform/cluster-element-editor/ai-agent-evals/components/runs/hooks/useTranscriptDialog', () => ({
    default: () => hoisted.state,
}));

const onClose = vi.fn();

const defaultProps = {onClose, resultId: 'r1', scenarioName: 'Happy path'};

beforeEach(() => {
    windowResizeObserver();
    hoisted.state.error = undefined;
    hoisted.state.groupedTurns = [];
    hoisted.state.isLoading = false;
    hoisted.state.transcriptData = undefined;
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('TranscriptDialog', () => {
    describe('rendering', () => {
        it('should title the dialog after the scenario', () => {
            render(<TranscriptDialog {...defaultProps} />);

            expect(screen.getByRole('heading', {name: 'Conversation Transcript - Happy path'})).toBeInTheDocument();
        });

        it('should describe what the dialog shows', () => {
            render(<TranscriptDialog {...defaultProps} />);

            expect(screen.getByText('Conversation transcript for this scenario result.')).toBeInTheDocument();
        });

        it('should render the close control', () => {
            render(<TranscriptDialog {...defaultProps} />);

            expect(screen.getByRole('button', {name: 'Close'})).toBeInTheDocument();
        });
    });

    describe('interactions', () => {
        it('should call onClose when the close button is clicked', async () => {
            const user = userEvent.setup();

            render(<TranscriptDialog {...defaultProps} />);

            await user.click(screen.getByRole('button', {name: 'Close'}));

            expect(onClose).toHaveBeenCalledTimes(1);
        });
    });

    describe('tool calls', () => {
        it('should show the tools the agent called with their input and output', async () => {
            hoisted.state.groupedTurns = [
                {
                    assistantMessage: {
                        content: 'It ships today',
                        role: 'assistant',
                        toolCalls: [{input: '{"orderId":7}', output: 'shipped', toolName: 'lookupOrder'}],
                    },
                    turnIndex: 1,
                    userMessage: {content: 'Where is my order?', role: 'user'},
                },
            ];
            hoisted.state.transcriptData = {messages: []};

            render(<TranscriptDialog {...defaultProps} />);

            await userEvent.click(screen.getByText('Tool: lookupOrder'));

            expect(screen.getByText('{"orderId":7}')).toBeInTheDocument();
            expect(screen.getByText('shipped')).toBeInTheDocument();
        });

        it('should name the agents of a container', async () => {
            hoisted.state.groupedTurns = [
                {
                    assistantMessage: {
                        agentReplies: [{agentName: 'Triage', reply: 'billing'}],
                        content: 'It costs 5',
                        role: 'assistant',
                        toolCalls: [{agentName: 'Billing', output: '5', toolName: 'getPrice'}],
                    },
                    turnIndex: 1,
                    userMessage: {content: 'What does it cost?', role: 'user'},
                },
            ];
            hoisted.state.transcriptData = {messages: []};

            render(<TranscriptDialog {...defaultProps} />);

            await userEvent.click(screen.getByText('Agent: Triage'));

            expect(screen.getByText('billing')).toBeInTheDocument();
            expect(screen.getByText('Tool: getPrice (Billing)')).toBeInTheDocument();
        });
    });
});
