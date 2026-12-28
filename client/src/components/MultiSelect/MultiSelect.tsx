import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    Command,
    CommandEmpty,
    CommandGroup,
    CommandInput,
    CommandItem,
    CommandList,
    CommandSeparator,
} from '@/components/ui/command';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {Separator} from '@/components/ui/separator';
import {CheckIcon, ChevronDown, CircleXIcon, Loader2Icon, XIcon} from 'lucide-react';
import {ButtonHTMLAttributes, ComponentType, ReactNode, forwardRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

export type MultiSelectOptionType = {
    label: string;
    value: string;
    description?: string;
    disabled?: boolean;
    icon?: ComponentType<{className?: string}>;
};

interface MultiSelectProps extends ButtonHTMLAttributes<HTMLButtonElement> {
    variant?: 'default' | 'destructive' | 'secondary';
    leadingIcon?: ReactNode;
    options: MultiSelectOptionType[];
    onValueChange: (value: string[]) => void;
    defaultValue?: string[];
    placeholder?: string;
    maxCount?: number;
    modalPopover?: boolean;
    optionsLoading?: boolean;
    className?: string;
    placeholderClassName?: string;
    searchable?: boolean;
    showFooter?: boolean;
    value?: string[];
}

export const MultiSelect = forwardRef<HTMLButtonElement, MultiSelectProps>(
    (
        {
            className,
            defaultValue = [],
            leadingIcon,
            maxCount = 3,
            modalPopover = false,
            onValueChange,
            options,
            optionsLoading = false,
            placeholder = 'Select...',
            placeholderClassName,
            searchable = false,
            showFooter = false,
            value,
            variant,
            ...props
        },
        ref
    ) => {
        const isControlled = value !== undefined;

        const [uncontrolledValues, setUncontrolledValues] = useState(defaultValue);

        const selectedValues = isControlled ? (Array.isArray(value) ? value : []) : uncontrolledValues;

        const [isPopoverOpen, setIsPopoverOpen] = useState(false);

        const updateValues = (newValues: string[]) => {
            if (!isControlled) {
                setUncontrolledValues(newValues);
            }

            onValueChange(newValues);
        };

        const toggleOption = (option: string) => {
            const newSelectedValues = selectedValues.includes(option)
                ? selectedValues.filter((value) => value !== option)
                : [...selectedValues, option];

            updateValues(newSelectedValues);
        };

        const handleClear = () => {
            updateValues([]);
        };

        const handleTogglePopover = () => setIsPopoverOpen((prev) => !prev);

        const clearExtraOptions = () => {
            const newSelectedValues = selectedValues.slice(0, maxCount);
            updateValues(newSelectedValues);
        };

        const selectableOptions = options.filter((option) => !option.disabled || selectedValues.includes(option.value));

        const toggleAll = () => {
            if (selectedValues.length === selectableOptions.length) {
                handleClear();
            } else {
                const allValues = selectableOptions.map((option) => option.value);

                updateValues(allValues);
            }
        };

        return (
            <Popover modal={modalPopover} onOpenChange={setIsPopoverOpen} open={isPopoverOpen}>
                <PopoverTrigger asChild>
                    <Button
                        ref={ref}
                        {...props}
                        className={twMerge(
                            'flex h-auto min-h-9 w-full items-center justify-between rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-1 text-sm font-normal text-primary hover:bg-surface-neutral-primary active:bg-surface-neutral-primary [&_svg]:pointer-events-auto',
                            leadingIcon && 'relative',
                            optionsLoading && 'cursor-not-allowed',
                            className
                        )}
                        disabled={!options.length || optionsLoading}
                        onClick={handleTogglePopover}
                    >
                        {leadingIcon && (
                            <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center rounded-l-md bg-surface-neutral-secondary px-3">
                                {leadingIcon}
                            </div>
                        )}

                        {selectedValues?.length > 0 && !optionsLoading && (
                            <div className="flex w-full items-center justify-between">
                                <div className={twMerge('flex flex-wrap items-center gap-y-2', leadingIcon && 'pl-9')}>
                                    {selectedValues.slice(0, maxCount).map((value) => {
                                        const option = options.find((o) => o.value === value);

                                        const IconComponent = option?.icon;

                                        const badgeStyleType =
                                            variant === 'destructive' ? 'destructive-filled' : 'secondary-filled';

                                        return (
                                            <Badge
                                                className="mr-1 cursor-default shadow-none transition delay-150 duration-300 ease-in-out"
                                                key={value}
                                                styleType={badgeStyleType}
                                            >
                                                {IconComponent && <IconComponent className="mr-2 size-4" />}

                                                <span aria-label={`${option?.label ?? option?.value}-selected`}>
                                                    {option?.label ?? option?.value}
                                                </span>

                                                <span
                                                    aria-label="remove-option"
                                                    className="ml-2 flex cursor-pointer items-center text-content-neutral-secondary hover:text-destructive"
                                                    onClick={(event) => {
                                                        event.stopPropagation();
                                                        toggleOption(value);
                                                    }}
                                                    role="presentation"
                                                >
                                                    <XIcon className="size-4" />
                                                </span>
                                            </Badge>
                                        );
                                    })}

                                    {selectedValues.length > maxCount && (
                                        <Badge
                                            aria-label="more-count"
                                            className="mr-1 cursor-default shadow-none transition delay-150 duration-300 ease-in-out"
                                            styleType="outline-outline"
                                        >
                                            {`+ ${selectedValues.length - maxCount} more`}

                                            <span
                                                aria-label="clear-extra-options"
                                                className="ml-2 flex cursor-pointer items-center text-content-neutral-secondary hover:text-destructive"
                                                onClick={(event) => {
                                                    event.stopPropagation();
                                                    clearExtraOptions();
                                                }}
                                                role="presentation"
                                            >
                                                <XIcon className="size-4" />
                                            </span>
                                        </Badge>
                                    )}
                                </div>

                                <div className="flex items-center justify-between">
                                    <CircleXIcon
                                        aria-label="clear-all"
                                        className="mr-1 cursor-pointer fill-content-neutral-secondary text-content-onsurface-primary hover:fill-destructive"
                                        onClick={(event) => {
                                            event.stopPropagation();
                                            handleClear();
                                        }}
                                    />

                                    <ChevronDown
                                        className={twMerge(
                                            'cursor-pointer text-content-neutral-secondary transition-transform duration-200',
                                            isPopoverOpen && 'rotate-180 transform'
                                        )}
                                    />
                                </div>
                            </div>
                        )}

                        {(optionsLoading || !selectedValues || selectedValues.length === 0) && (
                            <div className="mx-auto flex w-full items-center justify-between">
                                {optionsLoading ? (
                                    <span
                                        aria-label="Loading options..."
                                        className={twMerge(
                                            'flex items-center gap-2 text-sm text-content-neutral-secondary',
                                            leadingIcon && 'ml-9'
                                        )}
                                        role="status"
                                    >
                                        <Loader2Icon className="size-4 animate-spin" />
                                        Loading options...
                                    </span>
                                ) : (
                                    <span
                                        aria-label={placeholder}
                                        className={twMerge(
                                            'flex items-center text-sm text-primary',
                                            leadingIcon && 'ml-9',
                                            placeholderClassName
                                        )}
                                    >
                                        {placeholder}
                                    </span>
                                )}

                                <ChevronDown
                                    className={twMerge(
                                        'h-4 cursor-pointer text-content-neutral-secondary transition-transform duration-200',
                                        isPopoverOpen && 'rotate-180 transform'
                                    )}
                                />
                            </div>
                        )}
                    </Button>
                </PopoverTrigger>

                <PopoverContent
                    align="start"
                    className="w-(--radix-popover-trigger-width) p-0"
                    onEscapeKeyDown={() => setIsPopoverOpen(false)}
                >
                    <Command>
                        {searchable && <CommandInput className="my-1 h-8 border-0" placeholder="Search..." />}

                        <CommandList className="overflow-hidden">
                            <CommandEmpty>No results found.</CommandEmpty>

                            <CommandGroup>
                                <CommandItem className="cursor-pointer" key="all" onSelect={toggleAll}>
                                    <div
                                        className={twMerge(
                                            'flex size-4 items-center justify-center rounded-xs border border-stroke-neutral-tertiary',
                                            selectedValues?.length === selectableOptions.length
                                                ? 'border-surface-brand-primary bg-surface-brand-primary'
                                                : '[&_svg]:invisible'
                                        )}
                                    >
                                        <CheckIcon className="size-3.5 text-content-onsurface-primary" />
                                    </div>

                                    <span aria-label="Select All">Select All</span>
                                </CommandItem>

                                <CommandSeparator className="my-1.5" />

                                <div className="max-h-48 overflow-y-auto">
                                    {options.map((option) => {
                                        const isSelected = selectedValues?.includes(option.value);

                                        return (
                                            <CommandItem
                                                className="cursor-pointer"
                                                disabled={option.disabled && !isSelected}
                                                key={option.value}
                                                onSelect={() => toggleOption(option.value)}
                                            >
                                                <div
                                                    className={twMerge(
                                                        'flex size-4 items-center justify-center rounded-xs border border-stroke-neutral-tertiary',
                                                        isSelected
                                                            ? 'border-surface-brand-primary bg-surface-brand-primary'
                                                            : '[&_svg]:invisible'
                                                    )}
                                                >
                                                    <CheckIcon className="size-3.5 text-content-onsurface-primary" />
                                                </div>

                                                {option.icon && (
                                                    <option.icon className="mr-2 size-4 text-muted-foreground" />
                                                )}

                                                <span aria-label={option.label ?? option.value}>
                                                    {option.label ?? option.value}
                                                </span>

                                                {option.disabled && option.description && (
                                                    <span className="ml-auto text-xs text-content-neutral-secondary">
                                                        {option.description}
                                                    </span>
                                                )}
                                            </CommandItem>
                                        );
                                    })}
                                </div>
                            </CommandGroup>

                            {showFooter && (
                                <>
                                    <CommandSeparator className="my-1.5" />

                                    <CommandGroup>
                                        <div className="flex items-center justify-between">
                                            {selectedValues?.length > 0 && (
                                                <>
                                                    <CommandItem
                                                        aria-label="clear-all"
                                                        className="flex-1 cursor-pointer justify-center"
                                                        onSelect={handleClear}
                                                    >
                                                        Clear
                                                    </CommandItem>

                                                    <Separator className="flex h-full min-h-6" orientation="vertical" />
                                                </>
                                            )}

                                            <CommandItem
                                                className="max-w-full flex-1 cursor-pointer justify-center"
                                                onSelect={() => setIsPopoverOpen(false)}
                                            >
                                                Close
                                            </CommandItem>
                                        </div>
                                    </CommandGroup>
                                </>
                            )}
                        </CommandList>
                    </Command>
                </PopoverContent>
            </Popover>
        );
    }
);

MultiSelect.displayName = 'MultiSelect';
