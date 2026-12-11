import {fireEvent, render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import PropertyCopilotPopover from './PropertyCopilotPopover';

const baseProps = {
    error: null,
    generatedValue: null,
    hasValue: false,
    onApply: vi.fn(),
    onGenerate: vi.fn(),
    pending: false,
};

describe('PropertyCopilotPopover', () => {
    it('marks the Copilot as beta in its header', () => {
        render(<PropertyCopilotPopover {...baseProps} />);

        expect(screen.getByText('Copilot')).toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
    });

    it('submits the typed prompt via onGenerate', () => {
        const onGenerate = vi.fn();

        render(<PropertyCopilotPopover {...baseProps} onGenerate={onGenerate} />);

        fireEvent.change(screen.getByPlaceholderText(/describe/i), {target: {value: 'greet the user'}});
        fireEvent.click(screen.getByRole('button', {name: /generate/i}));

        expect(onGenerate).toHaveBeenCalledWith('greet the user');
    });

    it('disables generate while pending and shows a busy label', () => {
        render(<PropertyCopilotPopover {...baseProps} pending={true} />);

        expect(screen.getByRole('button', {name: /generating/i})).toBeDisabled();
    });

    it('renders an error message', () => {
        render(<PropertyCopilotPopover {...baseProps} error="boom" />);

        expect(screen.getByText('boom')).toBeInTheDocument();
    });

    it('previews the generated value and offers Insert when the field is empty', () => {
        const onApply = vi.fn();

        render(
            <PropertyCopilotPopover {...baseProps} generatedValue="generated text" hasValue={false} onApply={onApply} />
        );

        expect(screen.getByText('generated text')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: /insert/i}));

        expect(onApply).toHaveBeenCalledWith('generated text');
    });

    it('offers Replace when the field already has a value', () => {
        render(<PropertyCopilotPopover {...baseProps} generatedValue="generated text" hasValue={true} />);

        expect(screen.getByRole('button', {name: /replace/i})).toBeInTheDocument();
    });

    it('labels the generate button as Regenerate once a value exists', () => {
        render(<PropertyCopilotPopover {...baseProps} generatedValue="generated text" />);

        expect(screen.getByRole('button', {name: /regenerate/i})).toBeInTheDocument();
    });

    it('shows a busy Explain button while an explanation is pending', () => {
        render(<PropertyCopilotPopover {...baseProps} canExplain explainPending onExplain={vi.fn()} />);

        expect(screen.getByRole('button', {name: /explain/i})).toBeDisabled();
    });

    it('hides Explain when the popover cannot explain', () => {
        render(<PropertyCopilotPopover {...baseProps} onExplain={vi.fn()} />);

        expect(screen.queryByRole('button', {name: /explain/i})).not.toBeInTheDocument();
    });

    it('shows an error without a Fix button when no fix handler is given', () => {
        render(<PropertyCopilotPopover {...baseProps} explanation={{error: 'Broken', text: 'It is broken.'}} />);

        expect(screen.getByText('Broken')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /fix/i})).not.toBeInTheDocument();
    });

    it('asks for a change to the current value when the field has one', () => {
        render(<PropertyCopilotPopover {...baseProps} hasValue />);

        expect(screen.getByPlaceholderText(/describe a change to the current value/i)).toBeInTheDocument();
    });
});
