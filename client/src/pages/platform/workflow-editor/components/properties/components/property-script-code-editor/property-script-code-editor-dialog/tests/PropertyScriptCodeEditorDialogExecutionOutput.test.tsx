import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {fireEvent, render, resetAll, screen, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyScriptCodeEditorDialogExecutionOutput from '../PropertyScriptCodeEditorDialogExecutionOutput';

const hoisted = vi.hoisted(() => {
    return {
        copyTextToClipboard: vi.fn().mockResolvedValue(true),
        storeState: {
            scriptIsRunning: false,
            scriptTestExecution: undefined as
                | {
                      error?: {message: string};
                      output?: object | string;
                  }
                | undefined,
        },
    };
});

vi.mock('../stores/usePropertyScriptCodeEditorDialogStore', () => ({
    usePropertyScriptCodeEditorDialogStore: (selector: (state: unknown) => unknown) =>
        selector({
            scriptIsRunning: hoisted.storeState.scriptIsRunning,
            scriptTestExecution: hoisted.storeState.scriptTestExecution,
        }),
}));

vi.mock('@/shared/util/clipboard-utils', () => ({
    copyTextToClipboard: hoisted.copyTextToClipboard,
}));

vi.mock('react-json-view', () => ({
    default: ({src}: {src: object}) => <div data-testid="react-json-view">{JSON.stringify(src)}</div>,
}));

const renderOutput = () =>
    render(
        <TooltipProvider>
            <PropertyScriptCodeEditorDialogExecutionOutput />
        </TooltipProvider>
    );

describe('PropertyScriptCodeEditorDialogExecutionOutput', () => {
    beforeEach(() => {
        windowResizeObserver();
        hoisted.storeState.scriptIsRunning = false;
        hoisted.storeState.scriptTestExecution = undefined;
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    describe('when script is running', () => {
        it('should display running message', () => {
            hoisted.storeState.scriptIsRunning = true;

            renderOutput();

            expect(screen.getByText('Script is running...')).toBeInTheDocument();
        });
    });

    describe('when script has not been executed', () => {
        it('should display not executed message', () => {
            hoisted.storeState.scriptIsRunning = false;
            hoisted.storeState.scriptTestExecution = undefined;

            renderOutput();

            expect(screen.getByText('The script has not yet been executed.')).toBeInTheDocument();
        });
    });

    describe('when script has object output', () => {
        it('should render ReactJson component with output', async () => {
            hoisted.storeState.scriptIsRunning = false;
            hoisted.storeState.scriptTestExecution = {
                output: {key: 'value', nested: {data: 123}},
            };

            renderOutput();

            // Wait for Suspense to resolve
            const jsonView = await screen.findByTestId('react-json-view');

            expect(jsonView).toBeInTheDocument();
            expect(jsonView).toHaveTextContent('key');
            expect(jsonView).toHaveTextContent('value');
        });
    });

    describe('when script has string output', () => {
        it('should render output as text', () => {
            hoisted.storeState.scriptIsRunning = false;
            hoisted.storeState.scriptTestExecution = {
                output: 'Hello, World!' as unknown as object,
            };

            renderOutput();

            expect(screen.getByText('Hello, World!')).toBeInTheDocument();
        });
    });

    describe('when script has error', () => {
        it('should display error message', () => {
            hoisted.storeState.scriptIsRunning = false;
            hoisted.storeState.scriptTestExecution = {
                error: {message: 'Something went wrong'},
            };

            renderOutput();

            expect(screen.getByText('Error')).toBeInTheDocument();
            expect(screen.getByText('Something went wrong')).toBeInTheDocument();
        });
    });

    describe('when script has no output and no error', () => {
        it('should display no defined output message', () => {
            hoisted.storeState.scriptIsRunning = false;
            hoisted.storeState.scriptTestExecution = {};

            renderOutput();

            expect(screen.getByText('No defined output.')).toBeInTheDocument();
        });
    });

    describe('copy to clipboard', () => {
        it('copies the output as formatted JSON', async () => {
            hoisted.storeState.scriptTestExecution = {output: {count: 2, name: 'test'}};

            renderOutput();

            fireEvent.click(screen.getByRole('button', {name: 'Copy output'}));

            await waitFor(() => {
                expect(hoisted.copyTextToClipboard).toHaveBeenCalledWith(
                    JSON.stringify({count: 2, name: 'test'}, null, 2)
                );
            });
        });

        it('copies the error message', async () => {
            hoisted.storeState.scriptTestExecution = {error: {message: 'Something went wrong'}};

            renderOutput();

            fireEvent.click(screen.getByRole('button', {name: 'Copy output'}));

            await waitFor(() => {
                expect(hoisted.copyTextToClipboard).toHaveBeenCalledWith('Something went wrong');
            });
        });

        it('offers no copy button before the script has run', () => {
            renderOutput();

            expect(screen.queryByRole('button', {name: 'Copy output'})).not.toBeInTheDocument();
        });

        it('offers no copy button while the script is running', () => {
            hoisted.storeState.scriptIsRunning = true;
            hoisted.storeState.scriptTestExecution = {output: {count: 2}};

            renderOutput();

            expect(screen.queryByRole('button', {name: 'Copy output'})).not.toBeInTheDocument();
        });
    });
});
