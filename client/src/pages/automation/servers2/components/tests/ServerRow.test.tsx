import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ServerRow from '../ServerRow';

const renderRow = (overrides: Partial<Parameters<typeof ServerRow>[0]> = {}) => {
    const onEnabledChange = vi.fn();
    const onOpen = vi.fn();

    render(
        <TooltipProvider>
            <ul>
                <ServerRow
                    enabled
                    id="7"
                    lastModifiedDate="2026-05-04T10:00:00Z"
                    menu={<button type="button">Server actions</button>}
                    name="Support Desk"
                    onEnabledChange={onEnabledChange}
                    onOpen={onOpen}
                    tags={<span>billing</span>}
                    toolCountLabel="3 tools"
                    viewTransitionPrefix="mcp-server"
                    {...overrides}
                />
            </ul>
        </TooltipProvider>
    );

    return {onEnabledChange, onOpen};
};

describe('ServerRow', () => {
    it('shows the name, tool count, tags and modified date', () => {
        renderRow();

        expect(screen.getByRole('button', {name: 'Support Desk'})).toBeInTheDocument();
        expect(screen.getByText('3 tools')).toBeInTheDocument();
        expect(screen.getByText('billing')).toBeInTheDocument();
        expect(screen.getByText('May 4, 2026')).toBeInTheDocument();
    });

    it('opens the server when the row is clicked, but not from its switch, tags or menu', async () => {
        const {onEnabledChange, onOpen} = renderRow();

        await userEvent.click(screen.getByText('3 tools'));

        expect(onOpen).toHaveBeenCalledTimes(1);

        await userEvent.click(screen.getByRole('switch', {name: 'Enable Support Desk'}));
        await userEvent.click(screen.getByText('billing'));
        await userEvent.click(screen.getByRole('button', {name: 'Server actions'}));

        expect(onEnabledChange).toHaveBeenCalledWith(false);
        expect(onOpen).toHaveBeenCalledTimes(1);
    });

    it('opens the server from its name with the keyboard', async () => {
        const {onOpen} = renderRow();

        screen.getByRole('button', {name: 'Support Desk'}).focus();

        await userEvent.keyboard('{Enter}');

        expect(onOpen).toHaveBeenCalledTimes(1);
    });

    it('marks an enabled server without tools as needing attention', () => {
        renderRow({needsAttention: true, toolCountLabel: '0 tools'});

        expect(screen.getByText('Needs attention')).toBeInTheDocument();
    });

    it('shows a placeholder while the tool count is loading', () => {
        renderRow({toolCountLabel: undefined});

        expect(screen.getByTestId('server-tool-count-skeleton')).toBeInTheDocument();
    });

    it('shows a badge next to the name and the description on hover', async () => {
        renderRow({description: 'Answers billing questions', nameAddon: <span>Auth required</span>});

        expect(screen.getByText('Auth required')).toBeInTheDocument();

        await userEvent.hover(screen.getByRole('button', {name: 'Support Desk'}));

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Answers billing questions');
    });

    it('marks the row whose sheet is open', () => {
        renderRow({selected: true});

        expect(screen.getByRole('listitem')).toHaveAttribute('aria-current', 'true');
    });
});
