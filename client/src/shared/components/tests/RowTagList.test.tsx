import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import RowTagList, {type RowTagListProps} from '@/shared/components/RowTagList';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

const TAGS = [
    {id: 1, name: 'asset-files'},
    {id: 2, name: 'billing'},
    {id: 3, name: 'crm'},
    {id: 4, name: 'docs'},
];

const renderRowTagList = (props: Partial<RowTagListProps> = {}) => {
    const updateTagsMutation = {mutate: vi.fn()};

    render(
        <TooltipProvider>
            <RowTagList
                itemId={7}
                itemName="1TextHelper"
                tags={TAGS}
                updateTagsMutation={updateTagsMutation}
                {...props}
            />
        </TooltipProvider>
    );

    return updateTagsMutation;
};

describe('RowTagList', () => {
    it('shows two tag chips with their full names in the title and a "+N" chip for the rest', () => {
        renderRowTagList();

        expect(screen.getByTitle('asset-files')).toBeInTheDocument();
        expect(screen.getByTitle('billing')).toBeInTheDocument();
        expect(screen.queryByTitle('crm')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: '2 more tags: crm, docs'})).toHaveTextContent('+2');
    });

    it('names one hidden tag in the singular', () => {
        renderRowTagList({tags: TAGS.slice(0, 3)});

        expect(screen.getByRole('button', {name: '1 more tag: crm'})).toHaveTextContent('+1');
    });

    it('edits the tags in a popover that starts on "Add tag"', async () => {
        renderRowTagList();

        await userEvent.click(screen.getByRole('button', {name: 'Edit tags of 1TextHelper'}));

        expect(screen.getByRole('dialog', {name: 'Tags of 1TextHelper'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Add tag'})).toHaveFocus();
    });

    it('removes a tag through the mutation, keeping the others', async () => {
        const updateTagsMutation = renderRowTagList({tags: TAGS.slice(0, 2)});

        await userEvent.click(screen.getByRole('button', {name: 'Edit tags of 1TextHelper'}));

        const [removeFirstTagButton] = screen.getAllByRole('button', {name: 'Remove tag'});

        await userEvent.click(removeFirstTagButton);

        expect(updateTagsMutation.mutate).toHaveBeenCalledWith({id: 7, updateTagsRequest: {tags: [TAGS[1]]}});
    });

    it('offers to add a tag when there are none', () => {
        renderRowTagList({tags: []});

        expect(screen.getByRole('button', {name: 'Add a tag to 1TextHelper'})).toHaveTextContent('Tag');
    });

    it('shows the tags without an edit button when it is not editable', () => {
        renderRowTagList({editable: false});

        expect(screen.getByTitle('asset-files')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Edit tags of 1TextHelper'})).not.toBeInTheDocument();
    });
});
