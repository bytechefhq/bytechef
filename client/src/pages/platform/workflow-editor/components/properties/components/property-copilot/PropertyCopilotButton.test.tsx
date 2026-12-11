import {PropertyCopilotMode} from '@/shared/middleware/graphql-types';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyCopilotButton from './PropertyCopilotButton';

const explainMock = vi.fn();
const generateMock = vi.fn();
const copilotEnabledMock = vi.fn();
const hasEnabledAiProviderMock = vi.fn();

type GenerateResultType = {message: string | null; valid: boolean; value: string};

const createDeferredResult = () => {
    let resolveResult: (result: GenerateResultType) => void = () => {};

    const promise = new Promise<GenerateResultType>((resolve) => {
        resolveResult = resolve;
    });

    return {promise, resolveResult};
};

vi.mock('./useExplainPropertyValue', () => ({
    useExplainPropertyValue: () => ({explain: explainMock, isPending: false}),
}));

vi.mock('./useGeneratePropertyValue', () => ({
    useGeneratePropertyValue: () => ({generate: generateMock, isPending: false}),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: unknown) => unknown) =>
        selector({ai: {copilot: {enabled: copilotEnabledMock()}}}),
}));

vi.mock('@/shared/hooks/useHasEnabledAiProvider', () => ({
    useHasEnabledAiProvider: () => hasEnabledAiProviderMock(),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: ReactNode}) => <>{children}</>,
    TooltipContent: ({children}: {children: ReactNode}) => <div role="tooltip">{children}</div>,
    TooltipTrigger: ({children}: {children: ReactNode}) => <>{children}</>,
}));

describe('PropertyCopilotButton', () => {
    beforeEach(() => {
        explainMock.mockReset();
        generateMock.mockReset();
        copilotEnabledMock.mockReset().mockReturnValue(true);
        hasEnabledAiProviderMock.mockReset().mockReturnValue({hasEnabledAiProvider: true, isPending: false});
    });

    const baseProps = {
        dynamic: true,
        environmentId: 0,
        getCurrentValue: () => '',
        mode: PropertyCopilotMode.Text,
        onApply: vi.fn(),
        propertyPath: 'p',
        propertyType: 'STRING',
        workflowId: 'wf1',
        workflowNodeName: 'n1',
    };

    it('is hidden when copilot is disabled', () => {
        copilotEnabledMock.mockReturnValue(false);

        render(<PropertyCopilotButton {...baseProps} />);

        expect(screen.queryByLabelText(/copilot/i)).not.toBeInTheDocument();
    });

    it('is disabled and does not open the popover when disabled', () => {
        render(<PropertyCopilotButton {...baseProps} disabled />);

        const button = screen.getByLabelText(/copilot/i);

        expect(button).toBeDisabled();

        fireEvent.click(button);

        expect(screen.queryByPlaceholderText(/describe/i)).not.toBeInTheDocument();
    });

    it('passes the dynamic flag through to generate', async () => {
        generateMock.mockResolvedValue({message: null, valid: true, value: 'x'});

        render(<PropertyCopilotButton {...baseProps} dynamic={false} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        await waitFor(() => expect(generateMock).toHaveBeenCalledWith(expect.objectContaining({dynamic: false})));
    });

    it('previews the generated value and applies it on Insert', async () => {
        generateMock.mockResolvedValue({message: null, valid: true, value: 'Hi ${n1.name}'});
        const onApply = vi.fn();

        render(<PropertyCopilotButton {...baseProps} onApply={onApply} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        await waitFor(() => expect(screen.getByText('Hi ${n1.name}')).toBeInTheDocument());
        expect(generateMock).toHaveBeenCalledWith(
            expect.objectContaining({mode: PropertyCopilotMode.Text, prompt: 'greet'})
        );
        expect(onApply).not.toHaveBeenCalled();

        fireEvent.click(screen.getByRole('button', {name: /insert/i}));

        expect(onApply).toHaveBeenCalledWith('Hi ${n1.name}');
    });

    it('offers Replace when the field already has a value', async () => {
        generateMock.mockResolvedValue({message: null, valid: true, value: 'new value'});

        render(<PropertyCopilotButton {...baseProps} getCurrentValue={() => 'Hello'} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        await waitFor(() => expect(screen.getByRole('button', {name: /replace/i})).toBeInTheDocument());
    });

    it('ignores an earlier response that resolves after a later Generate click', async () => {
        const firstResult = createDeferredResult();
        const secondResult = createDeferredResult();

        generateMock.mockReturnValueOnce(firstResult.promise).mockReturnValueOnce(secondResult.promise);

        render(<PropertyCopilotButton {...baseProps} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        await act(async () => {
            secondResult.resolveResult({message: null, valid: true, value: 'second value'});
        });

        await act(async () => {
            firstResult.resolveResult({message: null, valid: true, value: 'first value'});
        });

        expect(screen.getByText('second value')).toBeInTheDocument();
        expect(screen.queryByText('first value')).not.toBeInTheDocument();
    });

    it('ignores a response that resolves after the popover was closed', async () => {
        const pendingResult = createDeferredResult();

        generateMock.mockReturnValueOnce(pendingResult.promise);

        render(<PropertyCopilotButton {...baseProps} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.click(screen.getByLabelText(/copilot/i));

        await act(async () => {
            pendingResult.resolveResult({message: null, valid: true, value: 'stale value'});
        });

        expect(screen.queryByText('stale value')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /insert/i})).not.toBeInTheDocument();
    });

    it('is disabled with an explanation when no AI provider is enabled', () => {
        hasEnabledAiProviderMock.mockReturnValue({hasEnabledAiProvider: false, isPending: false});

        render(<PropertyCopilotButton {...baseProps} />);

        const button = screen.getByLabelText(/copilot/i);

        expect(button).toBeDisabled();
        expect(screen.getByRole('tooltip')).toHaveTextContent('Enable an AI provider to use Copilot.');

        fireEvent.click(button);

        expect(screen.queryByPlaceholderText(/describe/i)).not.toBeInTheDocument();
    });

    it('stays enabled while the AI provider check is pending', () => {
        hasEnabledAiProviderMock.mockReturnValue({hasEnabledAiProvider: false, isPending: true});

        render(<PropertyCopilotButton {...baseProps} />);

        expect(screen.getByLabelText(/copilot/i)).toBeEnabled();
        expect(screen.getByRole('tooltip')).toHaveTextContent('Generate a value with Copilot');
    });

    it('names a formula in its tooltip when the field is in formula mode', () => {
        render(<PropertyCopilotButton {...baseProps} mode={PropertyCopilotMode.Formula} />);

        expect(screen.getByRole('tooltip')).toHaveTextContent('Generate a formula with Copilot');
    });

    const openAndGenerate = () => {
        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));
    };

    it('shows the validation message of an invalid result next to its value', async () => {
        generateMock.mockResolvedValue({message: 'Formula is invalid', valid: false, value: '=bad('});

        render(<PropertyCopilotButton {...baseProps} />);

        openAndGenerate();

        expect(await screen.findByText('Formula is invalid')).toBeInTheDocument();
        expect(screen.getByText('=bad(')).toBeInTheDocument();
    });

    it('falls back to a default message when an invalid result has none', async () => {
        generateMock.mockResolvedValue({message: null, valid: false, value: 'draft'});

        render(<PropertyCopilotButton {...baseProps} />);

        openAndGenerate();

        expect(await screen.findByText('The generated value could not be validated.')).toBeInTheDocument();
    });

    it('shows the error of a failed generation', async () => {
        generateMock.mockRejectedValue(new Error('No AI provider is enabled'));

        render(<PropertyCopilotButton {...baseProps} />);

        openAndGenerate();

        expect(await screen.findByText('No AI provider is enabled')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /insert/i})).not.toBeInTheDocument();
    });

    it('shows a generic error when a generation fails without an Error', async () => {
        generateMock.mockRejectedValue('boom');

        render(<PropertyCopilotButton {...baseProps} />);

        openAndGenerate();

        expect(await screen.findByText('Generation failed.')).toBeInTheDocument();
    });

    it('ignores a failure that arrives after the popover was closed', async () => {
        let rejectResult: (reason: Error) => void = () => {};

        generateMock.mockReturnValueOnce(
            new Promise((resolve, reject) => {
                rejectResult = reject;
            })
        );

        render(<PropertyCopilotButton {...baseProps} />);

        openAndGenerate();

        fireEvent.click(screen.getByLabelText(/copilot/i));
        fireEvent.click(screen.getByLabelText(/copilot/i));

        await act(async () => {
            rejectResult(new Error('late failure'));
        });

        expect(screen.queryByText('late failure')).not.toBeInTheDocument();
    });

    it('closes on a click outside and stays open on a click inside the panel', () => {
        render(<PropertyCopilotButton {...baseProps} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));

        const promptInput = screen.getByPlaceholderText(/describe/i);

        fireEvent.mouseDown(promptInput);

        expect(screen.getByPlaceholderText(/describe/i)).toBeInTheDocument();

        fireEvent.mouseDown(document.body);

        expect(screen.queryByPlaceholderText(/describe/i)).not.toBeInTheDocument();
    });

    it('positions the panel under the anchor and follows it on resize and scroll', () => {
        const anchor = document.createElement('div');
        const anchorRect = {bottom: 40, left: 10, width: 200};

        anchor.getBoundingClientRect = () => ({...anchorRect}) as DOMRect;

        document.body.appendChild(anchor);

        const {unmount} = render(<PropertyCopilotButton {...baseProps} anchorRef={{current: anchor}} />);

        fireEvent.click(screen.getByLabelText(/copilot/i));

        const positionedPanel = screen.getByPlaceholderText(/describe/i).closest('.fixed') as HTMLElement;

        expect(positionedPanel.parentElement).toBe(document.body);
        expect(positionedPanel.style.top).toBe('40px');
        expect(positionedPanel.style.left).toBe('10px');
        expect(positionedPanel.style.width).toBe('200px');

        anchorRect.bottom = 90;

        act(() => {
            window.dispatchEvent(new Event('resize'));
        });

        expect(positionedPanel.style.top).toBe('90px');

        anchorRect.left = 30;

        act(() => {
            window.dispatchEvent(new Event('scroll'));
        });

        expect(positionedPanel.style.left).toBe('30px');

        unmount();
        anchor.remove();
    });

    describe('with a current value', () => {
        const formulaProps = {
            ...baseProps,
            getCurrentValue: () => '=${trigger_1.total} *',
            mode: PropertyCopilotMode.Formula,
            propertyType: 'NUMBER',
        };

        it('sends the current value so Copilot edits it instead of starting over', async () => {
            generateMock.mockResolvedValue({message: null, valid: true, value: '=${trigger_1.total} * 2'});

            render(<PropertyCopilotButton {...formulaProps} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));

            const promptInput = screen.getByPlaceholderText(/describe a change to the current value/i);

            fireEvent.change(promptInput, {target: {value: 'double it'}});
            fireEvent.click(screen.getByRole('button', {name: /generate/i}));

            await waitFor(() =>
                expect(generateMock).toHaveBeenCalledWith(
                    expect.objectContaining({currentValue: '=${trigger_1.total} *', prompt: 'double it'})
                )
            );
        });

        it('sends no current value for an empty field', async () => {
            generateMock.mockResolvedValue({message: null, valid: true, value: 'x'});

            render(<PropertyCopilotButton {...baseProps} getCurrentValue={() => '   '} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));
            fireEvent.click(screen.getByRole('button', {name: /generate/i}));

            await waitFor(() =>
                expect(generateMock).toHaveBeenCalledWith(expect.objectContaining({currentValue: undefined}))
            );
            expect(screen.queryByRole('button', {name: /explain/i})).not.toBeInTheDocument();
        });

        it('offers Explain only for a formula', () => {
            render(<PropertyCopilotButton {...baseProps} getCurrentValue={() => 'Hello'} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));

            expect(screen.queryByRole('button', {name: /explain/i})).not.toBeInTheDocument();
        });

        it('explains a working formula without offering a fix', async () => {
            explainMock.mockResolvedValue({error: null, explanation: 'It doubles the order total.'});

            render(<PropertyCopilotButton {...formulaProps} getCurrentValue={() => '=${trigger_1.total} * 2'} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));

            await waitFor(() => expect(screen.getByText('It doubles the order total.')).toBeInTheDocument());
            expect(explainMock).toHaveBeenCalledWith({
                environmentId: 0,
                propertyPath: 'p',
                propertyType: 'NUMBER',
                value: '=${trigger_1.total} * 2',
                workflowId: 'wf1',
                workflowNodeName: 'n1',
            });
            expect(screen.queryByRole('button', {name: /fix/i})).not.toBeInTheDocument();
        });

        it('shows why a broken formula fails and fixes it on request', async () => {
            explainMock.mockResolvedValue({
                error: 'Unexpected end of expression',
                explanation: 'The formula ends with a dangling operator.',
            });
            generateMock.mockResolvedValue({message: null, valid: true, value: '=${trigger_1.total} * 2'});

            const onApply = vi.fn();

            render(<PropertyCopilotButton {...formulaProps} onApply={onApply} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));

            await waitFor(() => expect(screen.getByText('Unexpected end of expression')).toBeInTheDocument());
            expect(screen.getByText('The formula ends with a dangling operator.')).toBeInTheDocument();

            fireEvent.click(screen.getByRole('button', {name: /fix/i}));

            await waitFor(() =>
                expect(generateMock).toHaveBeenCalledWith(
                    expect.objectContaining({
                        currentValue: '=${trigger_1.total} *',
                        mode: PropertyCopilotMode.Formula,
                        prompt: 'Fix the formula so that it evaluates without errors.',
                    })
                )
            );

            fireEvent.click(await screen.findByRole('button', {name: /replace/i}));

            expect(onApply).toHaveBeenCalledWith('=${trigger_1.total} * 2');
        });

        it('shows the message when explaining fails', async () => {
            explainMock.mockRejectedValue(new Error('No AI provider is enabled'));

            render(<PropertyCopilotButton {...formulaProps} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));

            await waitFor(() => expect(screen.getByText('No AI provider is enabled')).toBeInTheDocument());
        });

        it('falls back to a generic message for a non-Error explain failure', async () => {
            explainMock.mockRejectedValue('boom');

            render(<PropertyCopilotButton {...formulaProps} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));

            await waitFor(() => expect(screen.getByText('Explanation failed.')).toBeInTheDocument());
        });

        it('does not call the server when the formula was cleared before Explain', () => {
            let currentValue = '=${a}';

            render(<PropertyCopilotButton {...formulaProps} getCurrentValue={() => currentValue} />);

            fireEvent.click(screen.getByLabelText(/copilot/i));

            currentValue = '';

            fireEvent.click(screen.getByRole('button', {name: /explain/i}));

            expect(explainMock).not.toHaveBeenCalled();
        });

        it('ignores an explain failure that arrives after the popover was closed', async () => {
            let rejectExplanation: (reason: Error) => void = () => {};

            explainMock.mockReturnValue(
                new Promise((_resolve, reject) => {
                    rejectExplanation = reject;
                })
            );

            render(<PropertyCopilotButton {...formulaProps} />);

            const copilotButton = screen.getByLabelText(/copilot/i);

            fireEvent.click(copilotButton);
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));
            fireEvent.click(copilotButton);
            fireEvent.click(copilotButton);

            await act(async () => rejectExplanation(new Error('late failure')));

            expect(screen.queryByText('late failure')).not.toBeInTheDocument();
        });

        it('ignores an explanation that arrives after the popover was closed', async () => {
            let resolveExplanation: (value: {error: null; explanation: string}) => void = () => {};

            explainMock.mockReturnValue(
                new Promise((resolve) => {
                    resolveExplanation = resolve;
                })
            );

            render(<PropertyCopilotButton {...formulaProps} />);

            const copilotButton = screen.getByLabelText(/copilot/i);

            fireEvent.click(copilotButton);
            fireEvent.click(screen.getByRole('button', {name: /explain/i}));
            fireEvent.click(copilotButton);
            fireEvent.click(copilotButton);

            await act(async () => resolveExplanation({error: null, explanation: 'late'}));

            expect(screen.queryByText('late')).not.toBeInTheDocument();
        });
    });
});
