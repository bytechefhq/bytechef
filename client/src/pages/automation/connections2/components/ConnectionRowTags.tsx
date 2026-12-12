import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import TagList from '@/shared/components/TagList';
import {Tag} from '@/shared/middleware/automation/configuration';
import {useUpdateConnectionTagsMutation} from '@/shared/mutations/automation/connectionTags.mutations';
import {ConnectionKeys} from '@/shared/queries/automation/connections.queries';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, TagIcon} from 'lucide-react';
import {type ComponentProps, useState} from 'react';
import {twMerge} from 'tailwind-merge';

const VISIBLE_TAG_COUNT = 2;

const TAG_CHIP_CLASS_NAME =
    'inline-flex h-5 max-w-28 items-center rounded-full border border-stroke-neutral-secondary px-2 text-xs text-content-neutral-secondary';

// Tag chips give up width, down to an ellipsis, when the cell is narrower than its tags; the "+N" chip and the edit
// button never do. So the tags never spill into the status column, and the full names stay in each chip's title.
// The chips split the room equally (a zero basis, growing alike) but none grows past its own name, so a short tag
// keeps a tight chip and a long one takes what the short one leaves. The 7rem cap moves to the label inside.
const SHRINKING_TAG_CHIP_CLASS_NAME = 'min-w-0 grow basis-0 max-w-fit';

const TAG_LABEL_CLASS_NAME = 'max-w-24 truncate';

const FIXED_WIDTH_CLASS_NAME = 'shrink-0';

// The button is drawn at 20px to sit level with the chips; the pseudo-element grows what a finger can hit to 24 by
// 28px, on the right and vertically only, so it never covers the "+N" button to its left.
const EDIT_BUTTON_CLASS_NAME =
    'relative shrink-0 text-content-neutral-secondary after:absolute after:-inset-y-1 after:left-0 after:-right-1 opacity-0 group-focus-within/list-row:opacity-100 group-hover/list-row:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100 [@media(hover:none)]:opacity-100';

interface ConnectionRowTagsProps {
    connectionId: number;
    connectionName: string;
    remainingTags?: Tag[];
    tags: Tag[];
}

interface ConnectionRowTagListProps extends ConnectionRowTagsProps {
    editable?: boolean;
    updateTagsMutation?: ComponentProps<typeof TagList>['updateTagsMutation'];
}

/**
 * Up to two tag chips and a "+N" chip for the rest. Editing lives in a popover behind a button that shows on row
 * hover or keyboard focus, so a page that is mostly read does not repeat an "Add tag" button on every row.
 */
export const ConnectionRowTagList = ({
    connectionId,
    connectionName,
    editable = true,
    remainingTags,
    tags,
    updateTagsMutation,
}: ConnectionRowTagListProps) => {
    const [editorOpen, setEditorOpen] = useState(false);

    const visibleTags = tags.slice(0, VISIBLE_TAG_COUNT);

    const hiddenTags = tags.slice(VISIBLE_TAG_COUNT);

    const hasTags = tags.length > 0;

    return (
        <div className="flex min-w-0 items-center gap-1" data-interactive>
            {visibleTags.map((tag) => (
                <span
                    className={twMerge(TAG_CHIP_CLASS_NAME, SHRINKING_TAG_CHIP_CLASS_NAME)}
                    key={tag.id ?? tag.name}
                    title={tag.name}
                >
                    <span className={TAG_LABEL_CLASS_NAME}>{tag.name}</span>
                </span>
            ))}

            {hiddenTags.length > 0 && (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <button
                            aria-label={`${hiddenTags.length} more ${hiddenTags.length === 1 ? 'tag' : 'tags'}: ${hiddenTags.map((tag) => tag.name).join(', ')}`}
                            className={twMerge(
                                TAG_CHIP_CLASS_NAME,
                                FIXED_WIDTH_CLASS_NAME,
                                'cursor-default tabular-nums focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none'
                            )}
                            type="button"
                        >
                            +{hiddenTags.length}
                        </button>
                    </TooltipTrigger>

                    <TooltipContent>{hiddenTags.map((tag) => tag.name).join(', ')}</TooltipContent>
                </Tooltip>
            )}

            {editable && updateTagsMutation && (
                <Popover onOpenChange={setEditorOpen} open={editorOpen}>
                    <PopoverTrigger asChild>
                        {hasTags ? (
                            <Button
                                aria-label={`Edit tags of ${connectionName}`}
                                className={EDIT_BUTTON_CLASS_NAME}
                                icon={<TagIcon />}
                                size="iconXxs"
                                variant="ghost"
                            />
                        ) : (
                            <Button
                                aria-label={`Add a tag to ${connectionName}`}
                                className={EDIT_BUTTON_CLASS_NAME}
                                icon={<PlusIcon />}
                                label="Tag"
                                size="xxs"
                                variant="ghost"
                            />
                        )}
                    </PopoverTrigger>

                    <PopoverContent
                        align="start"
                        aria-label={`Tags of ${connectionName}`}
                        className="w-auto max-w-md p-2"
                        onOpenAutoFocus={(event) => {
                            // Radix focuses the first button, which is the remove button of the first tag, so a stray
                            // Enter would remove it. Start on "Add tag" instead.
                            event.preventDefault();

                            const addTagButton = Array.from(
                                (event.currentTarget as HTMLElement).querySelectorAll('button')
                            ).find((button) => button.textContent?.trim() === 'Add tag');

                            addTagButton?.focus();
                        }}
                    >
                        <TagList
                            getRequest={(id, updatedTags) => ({
                                id: id!,
                                updateTagsRequest: {
                                    tags: updatedTags,
                                },
                            })}
                            id={connectionId}
                            remainingTags={remainingTags}
                            tags={tags}
                            updateTagsMutation={updateTagsMutation}
                        />
                    </PopoverContent>
                </Popover>
            )}
        </div>
    );
};

const ConnectionRowTags = (props: ConnectionRowTagsProps) => {
    const queryClient = useQueryClient();

    const updateConnectionTagsMutation = useUpdateConnectionTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connectionTags});
        },
    });

    return <ConnectionRowTagList {...props} updateTagsMutation={updateConnectionTagsMutation} />;
};

export default ConnectionRowTags;
