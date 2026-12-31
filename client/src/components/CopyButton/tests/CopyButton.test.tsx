import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {act, render, screen, userEvent} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import CopyButton from '../CopyButton';

const hoisted = vi.hoisted(() => ({
    copyTextToClipboard: vi.fn(),
    toast: Object.assign(vi.fn(), {error: vi.fn()}),
}));

vi.mock('@/shared/util/clipboard-utils', () => ({
    copyTextToClipboard: hoisted.copyTextToClipboard,
}));

vi.mock('sonner', () => ({
    toast: hoisted.toast,
}));

describe('CopyButton', () => {
    beforeEach(() => {
        hoisted.copyTextToClipboard.mockReset();
        hoisted.copyTextToClipboard.mockResolvedValue(true);
        hoisted.toast.mockReset();
        hoisted.toast.error.mockReset();
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('copies the value and shows a check', async () => {
        render(<CopyButton aria-label="Copy URL" value="https://example.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Copy URL'}));

        expect(hoisted.copyTextToClipboard).toHaveBeenCalledWith('https://example.com');
        expect(await screen.findByRole('button', {name: 'Copied'})).toBeInTheDocument();
        expect(document.querySelector('.lucide-check')).toBeInTheDocument();
        expect(document.querySelector('.lucide-copy')).not.toBeInTheDocument();
    });

    it('shows the copied message when one is given', async () => {
        render(<CopyButton copiedMessage="URL copied." label="Copy" value="https://example.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Copy'}));

        expect(hoisted.toast).toHaveBeenCalledWith('URL copied.');
    });

    it('does not confirm the copy when the clipboard write fails', async () => {
        hoisted.copyTextToClipboard.mockResolvedValue(false);

        render(<CopyButton aria-label="Copy URL" copiedMessage="URL copied." value="https://example.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Copy URL'}));

        expect(hoisted.toast.error).toHaveBeenCalledWith('Failed to copy to clipboard.');
        expect(hoisted.toast).not.toHaveBeenCalled();
        expect(screen.getByRole('button', {name: 'Copy URL'})).toBeInTheDocument();
        expect(document.querySelector('.lucide-check')).not.toBeInTheDocument();
    });

    it('goes back to the copy icon after two seconds', async () => {
        vi.useFakeTimers();

        render(<CopyButton aria-label="Copy URL" value="https://example.com" />);

        await act(async () => {
            screen.getByRole('button', {name: 'Copy URL'}).click();
        });

        expect(screen.getByRole('button', {name: 'Copied'})).toBeInTheDocument();

        act(() => {
            vi.advanceTimersByTime(2000);
        });

        expect(screen.getByRole('button', {name: 'Copy URL'})).toBeInTheDocument();
    });

    it('stays visible while it shows the check', async () => {
        render(<CopyButton aria-label="Copy URL" className="invisible group-hover:visible" value="value" />);

        expect(screen.getByRole('button', {name: 'Copy URL'})).toHaveClass('invisible');

        await userEvent.click(screen.getByRole('button', {name: 'Copy URL'}));

        const copiedButton = await screen.findByRole('button', {name: 'Copied'});

        expect(copiedButton).toHaveClass('visible');
        expect(copiedButton).not.toHaveClass('invisible');
    });

    it('shows its tooltip text as the accessible name', () => {
        render(
            <TooltipProvider>
                <CopyButton tooltip="Copy static workflow webhook trigger url" value="value" />
            </TooltipProvider>
        );

        expect(screen.getByRole('button', {name: 'Copy static workflow webhook trigger url'})).toBeInTheDocument();
    });

    it('show Copied! in the tooltip after a successful copy', async () => {
        render(
            <TooltipProvider>
                <CopyButton tooltip="Copy URL" value="https://example.com" />
            </TooltipProvider>
        );
            const copyButton = screen.getByRole('button', {name: 'Copy URL'});
            await userEvent.click(copyButton);
            await screen.findByRole('button', {name: 'Copied'});
            await userEvent.unhover(copyButton);
            await userEvent.hover(copyButton);
            const tooltip = await screen.findByRole('tooltip');
            expect(tooltip).toHaveTextContent('Copied!');
    });
});
