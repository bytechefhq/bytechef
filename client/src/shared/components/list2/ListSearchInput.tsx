import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {SearchIcon} from 'lucide-react';
import {type Ref} from 'react';
import {twMerge} from 'tailwind-merge';

interface ListSearchInputProps {
    onSearchTextChange: (searchText: string) => void;
    searchInputRef?: Ref<HTMLInputElement>;
    searchLabel: string;
    searchPlaceholder: string;
    searchText: string;
    shortcutHint?: boolean;
}

const ListSearchInput = ({
    onSearchTextChange,
    searchInputRef,
    searchLabel,
    searchPlaceholder,
    searchText,
    shortcutHint = true,
}: ListSearchInputProps) => (
    <div
        className={twMerge(
            'group/search relative w-8 min-w-0 shrink-0 transition-[width] duration-200 focus-within:w-48 sm:focus-within:w-64',
            searchText && 'w-48 sm:w-64'
        )}
    >
        <SearchIcon
            aria-hidden="true"
            className="pointer-events-none absolute top-1/2 left-2 size-4 -translate-y-1/2 text-content-neutral-secondary"
        />

        <Input
            aria-label={searchLabel}
            className={twMerge(
                'h-8 w-full cursor-pointer pr-0 pl-8 text-ellipsis placeholder:text-transparent focus:cursor-text focus:pr-8 focus:placeholder:text-content-neutral-secondary [&::-webkit-search-cancel-button]:hidden',
                searchText && 'cursor-text pr-8'
            )}
            onChange={(event) => onSearchTextChange(event.target.value)}
            onKeyDown={(event) => {
                if (event.key === 'Escape' && searchText) {
                    event.stopPropagation();

                    onSearchTextChange('');
                }
            }}
            placeholder={searchPlaceholder}
            ref={searchInputRef}
            type="search"
            value={searchText}
        />

        {searchText ? (
            <Button
                aria-label="Clear search"
                className="absolute top-1/2 right-1 -translate-y-1/2"
                label="Clear"
                onClick={() => onSearchTextChange('')}
                size="xxs"
                variant="ghost"
            />
        ) : shortcutHint ? (
            <kbd className="pointer-events-none absolute top-1/2 right-2 hidden -translate-y-1/2 rounded border border-stroke-neutral-secondary px-1.5 font-sans text-xs text-content-neutral-secondary sm:group-focus-within/search:block">
                /
            </kbd>
        ) : null}
    </div>
);

export default ListSearchInput;
