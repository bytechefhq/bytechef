import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/DropdownMenu/DropdownMenu';
import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import ProjectListItemPublishMenuItem from './ProjectListItemPublishMenuItem';

const renderPublishMenuItem = (publishDisabledReason: string | undefined, onClick = vi.fn()) => {
    render(
        <TooltipProvider>
            <DropdownMenu open>
                <DropdownMenuTrigger>More Project Actions</DropdownMenuTrigger>

                <DropdownMenuContent>
                    <ProjectListItemPublishMenuItem onClick={onClick} publishDisabledReason={publishDisabledReason} />
                </DropdownMenuContent>
            </DropdownMenu>
        </TooltipProvider>
    );

    return onClick;
};

describe('ProjectListItemPublishMenuItem', () => {
    it('should disable publishing and explain why when there is a reason not to', async () => {
        const onClick = renderPublishMenuItem('Add a workflow before publishing the project.');

        const publishMenuItem = screen.getByRole('menuitem', {name: 'Publish Project'});

        expect(publishMenuItem).toHaveAttribute('data-disabled');

        await userEvent.hover(publishMenuItem.parentElement!);

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Add a workflow before publishing the project.');

        await userEvent.click(publishMenuItem, {pointerEventsCheck: 0});

        expect(onClick).not.toHaveBeenCalled();
    });

    it('should publish when nothing stands in the way', async () => {
        const onClick = renderPublishMenuItem(undefined);

        const publishMenuItem = screen.getByRole('menuitem', {name: 'Publish Project'});

        expect(publishMenuItem).not.toHaveAttribute('data-disabled');

        await userEvent.click(publishMenuItem);

        expect(onClick).toHaveBeenCalledTimes(1);
    });
});
