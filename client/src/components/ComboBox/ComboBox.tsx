import Button from '@/components/Button/Button';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import {Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList} from '@/components/ui/command';
import {Popover, PopoverTrigger} from '@/components/ui/popover';
import {cn} from '@/shared/util/cn-utils';
import {defaultFilter} from 'cmdk';
import {CheckIcon, ChevronsUpDownIcon} from 'lucide-react';
import {Popover as PopoverPrimitive} from 'radix-ui';
import {FC, FocusEventHandler, ReactNode, useCallback, useLayoutEffect, useRef, useState} from 'react';

export type ComboBoxItemType = {
    group?: string;
    icon?: string;
    label: string | ReactNode;
    /* eslint-disable @typescript-eslint/no-explicit-any */
    value: any;
    [key: string]: unknown;
};

export interface ComboBoxProps {
    'aria-label'?: string;
    disabled?: boolean;
    emptyMessage?: string;
    items: ComboBoxItemType[];
    maxHeight?: boolean;
    name?: string;
    onBlur?: FocusEventHandler;
    onChange?: (item?: ComboBoxItemType) => void;
    onOpen?: () => void;
    onSearchChange?: (search: string) => void;
    placeholder?: string;
    /* eslint-disable @typescript-eslint/no-explicit-any */
    value?: any;
}

interface ComboBoxCommandItemProps {
    children: ReactNode;
    onSelect: () => void;
    searchValue?: string;
    value: string;
}

const filterByKeywords = (value: string, search: string, keywords?: string[]) =>
    keywords?.length ? defaultFilter(keywords.join(' '), search) : 1;

const ComboBoxCommandItem = ({children, onSelect, searchValue, value}: ComboBoxCommandItemProps) => {
    const [renderedText, setRenderedText] = useState('');

    const itemRef = useRef<HTMLDivElement | null>(null);

    const searchKeywords = searchValue ? [renderedText, searchValue] : [renderedText];

    const readRenderedText = useCallback(() => {
        if (itemRef.current) {
            setRenderedText(itemRef.current.textContent?.trim() ?? '');
        }
    }, []);

    const handleItemRef = useCallback(
        (element: HTMLDivElement | null) => {
            itemRef.current = element;

            readRenderedText();
        },
        [readRenderedText]
    );

    useLayoutEffect(() => readRenderedText(), [children, readRenderedText]);

    return (
        <CommandItem
            key={renderedText}
            keywords={renderedText ? searchKeywords : undefined}
            onSelect={onSelect}
            ref={handleItemRef}
            value={value}
        >
            {children}
        </CommandItem>
    );
};

const ComboBox: FC<ComboBoxProps> = ({
    'aria-label': ariaLabel,
    disabled,
    emptyMessage,
    items,
    name,
    onBlur,
    onChange,
    onOpen,
    onSearchChange,
    placeholder = 'Select...',
    value,
}: ComboBoxProps) => {
    const [open, setOpen] = useState(false);

    const handleOpenChange = (isOpen: boolean) => {
        setOpen(isOpen);

        if (isOpen && onOpen) {
            onOpen();
        }

        if (!isOpen && onSearchChange) {
            onSearchChange('');
        }
    };

    const renderCommandItem = (comboBoxItem: ComboBoxItemType) => (
        <ComboBoxCommandItem
            key={comboBoxItem.value}
            onSelect={() => {
                handleOpenChange(false);

                if (onChange) {
                    onChange(comboBoxItem);
                }
            }}
            searchValue={typeof comboBoxItem.value === 'string' ? comboBoxItem.value : undefined}
            value={String(comboBoxItem.value)}
        >
            {comboBoxItem.icon && <LazyLoadSVG className="mr-2 size-6 flex-none" src={comboBoxItem.icon} />}

            {comboBoxItem.label}

            <CheckIcon className={cn('ml-auto size-4', comboBoxItem.value === value ? 'opacity-100' : 'opacity-0')} />
        </ComboBoxCommandItem>
    );

    const itemGroups = items.reduce<{group?: string; items: ComboBoxItemType[]}[]>((groups, comboBoxItem) => {
        const itemGroup = groups.find((group) => group.group === comboBoxItem.group);

        if (itemGroup) {
            itemGroup.items.push(comboBoxItem);
        } else {
            groups.push({group: comboBoxItem.group, items: [comboBoxItem]});
        }

        return groups;
    }, []);

    const item = items.find((item) => item.value === value);

    return (
        <Popover modal onOpenChange={handleOpenChange} open={open}>
            <PopoverTrigger asChild onBlur={onBlur}>
                <Button
                    aria-expanded={open}
                    aria-label={ariaLabel}
                    className="w-full justify-between"
                    disabled={disabled}
                    name={name}
                    role="combobox"
                    variant="outline"
                >
                    {value ? (
                        <span className="flex w-full items-center">
                            {item?.icon && <LazyLoadSVG className="mr-2 size-6 flex-none" src={item?.icon} />}

                            {item?.label}
                        </span>
                    ) : (
                        placeholder
                    )}

                    <ChevronsUpDownIcon className="ml-2 size-4 shrink-0 opacity-50" />
                </Button>
            </PopoverTrigger>

            <PopoverPrimitive.Portal>
                <PopoverPrimitive.Content
                    align="start"
                    className="z-50 w-72 min-w-combo-box-popper-anchor-width rounded-md border bg-popover p-0 text-popover-foreground shadow-md outline-hidden data-[side=bottom]:slide-in-from-top-2 data-[side=left]:slide-in-from-right-2 data-[side=right]:slide-in-from-left-2 data-[side=top]:slide-in-from-bottom-2 data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=closed]:zoom-out-95 data-[state=open]:animate-in data-[state=open]:fade-in-0 data-[state=open]:zoom-in-95"
                >
                    <Command filter={filterByKeywords} shouldFilter={!onSearchChange}>
                        <CommandInput
                            className="h-9 border-none ring-0"
                            onValueChange={onSearchChange}
                            placeholder="Search..."
                        />

                        <CommandList>
                            <CommandEmpty className="px-3 py-6 text-left text-sm">
                                {emptyMessage ?? 'No item found.'}
                            </CommandEmpty>

                            {itemGroups.map((itemGroup) => (
                                <CommandGroup heading={itemGroup.group} key={itemGroup.group ?? ''}>
                                    {itemGroup.items.map(renderCommandItem)}
                                </CommandGroup>
                            ))}
                        </CommandList>
                    </Command>
                </PopoverPrimitive.Content>
            </PopoverPrimitive.Portal>
        </Popover>
    );
};

export default ComboBox;
