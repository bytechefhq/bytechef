import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {AiAutoMemoryI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {format} from 'date-fns';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {ReactNode, useMemo} from 'react';
import {twMerge} from 'tailwind-merge';

import {MEMORY_ROW_AREA_CLASS_NAMES, parseMemoryDate} from './memoryRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface MemoryRow2Props<MemoryType extends AiAutoMemoryI> {
    children?: ReactNode;
    deletable: boolean;
    editable: boolean;
    gridClassName: string;
    memory: MemoryType;
    onDelete: (memory: MemoryType) => void;
    onEdit: (memory: MemoryType) => void;
    onView: (memory: MemoryType) => void;
}

const MemoryRow2 = <MemoryType extends AiAutoMemoryI>({
    children,
    deletable,
    editable,
    gridClassName,
    memory,
    onDelete,
    onEdit,
    onView,
}: MemoryRow2Props<MemoryType>) => {
    const updatedDate = useMemo(() => parseMemoryDate(memory.updatedAt), [memory.updatedAt]);

    return (
        <li className={LIST_ROW_CLASS_NAME} data-memory-id={memory.id} {...listRowAttributes(`memory-${memory.id}`)}>
            <div
                className={twMerge(gridClassName, LIST_ROW_CONTENT_CLASS_NAME, LIST_ROW_HOVER_CLASS_NAME)}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                        onView(memory);
                    }
                }}
                role="presentation"
            >
                <div className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.name, 'flex flex-col items-start')}>
                    <button className={LIST_ROW_NAME_BUTTON_CLASS_NAME} onClick={() => onView(memory)} type="button">
                        {memory.title}
                    </button>

                    <span className="max-w-full truncate text-xs text-content-neutral-secondary">{memory.name}</span>
                </div>

                {children}

                <div className={MEMORY_ROW_AREA_CLASS_NAMES.date}>
                    {updatedDate ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Updated </span>

                                    {format(updatedDate, DATE_FORMAT)}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Updated ${format(updatedDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">-</span>
                    )}
                </div>

                <div className={MEMORY_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    {(deletable || editable) && (
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${memory.title}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                {editable && (
                                    <DropdownMenuItem
                                        icon={<PencilIcon />}
                                        label="Edit"
                                        onClick={() => onEdit(memory)}
                                    />
                                )}

                                {deletable && editable && <DropdownMenuSeparator />}

                                {deletable && (
                                    <DropdownMenuItem
                                        icon={<Trash2Icon />}
                                        label="Delete"
                                        onClick={() => onDelete(memory)}
                                        variant="destructive"
                                    />
                                )}
                            </DropdownMenuContent>
                        </DropdownMenu>
                    )}
                </div>
            </div>
        </li>
    );
};

export default MemoryRow2;
