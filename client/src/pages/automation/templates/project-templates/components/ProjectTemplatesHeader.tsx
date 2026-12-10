import {Input} from '@/components/Input/Input';
import {ArrowLeftIcon, SearchIcon, XIcon} from 'lucide-react';
import {ChangeEvent, KeyboardEvent, RefObject, useId} from 'react';
import {Link} from 'react-router-dom';

interface ProjectTemplatesHeaderProps {
    countLabel?: string;
    onClearQuery: () => void;
    onQueryChange: (query: string) => void;
    /** ArrowDown from the search box moves into the results. */
    onSearchArrowDown: () => void;
    /** Enter in the search box opens the result when only one is left. */
    onSearchEnter: () => void;
    query: string;
    searchInputRef: RefObject<HTMLInputElement | null>;
    showSearch: boolean;
}

const ProjectTemplatesHeader = ({
    countLabel,
    onClearQuery,
    onQueryChange,
    onSearchArrowDown,
    onSearchEnter,
    query,
    searchInputRef,
    showSearch,
}: ProjectTemplatesHeaderProps) => {
    const searchInputId = useId();

    const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
        if (event.key === 'Escape' && query) {
            event.preventDefault();

            onClearQuery();
        } else if (event.key === 'Enter') {
            event.preventDefault();

            onSearchEnter();
        } else if (event.key === 'ArrowDown') {
            event.preventDefault();

            onSearchArrowDown();
        }
    };

    return (
        <header className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-b border-stroke-neutral-secondary bg-surface-neutral-primary px-4 py-3 md:px-6">
            <div className="flex min-w-0 flex-col gap-0.5">
                <Link
                    className="inline-flex w-fit items-center gap-1 rounded-sm text-sm text-content-neutral-secondary hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                    to="/automation/projects"
                >
                    <ArrowLeftIcon className="size-3.5" />
                    Projects
                </Link>

                <div className="flex flex-wrap items-baseline gap-x-3 gap-y-0.5">
                    <h1 className="text-lg font-semibold tracking-tight text-content-neutral-primary">
                        Project templates
                    </h1>

                    {countLabel && <span className="text-sm text-content-neutral-secondary">{countLabel}</span>}
                </div>
            </div>

            {showSearch && (
                <div className="relative w-full sm:w-80" role="search">
                    <label className="sr-only" htmlFor={searchInputId}>
                        Search project templates
                    </label>

                    <SearchIcon
                        aria-hidden="true"
                        className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-content-neutral-secondary"
                    />

                    <Input
                        aria-keyshortcuts="/"
                        className="h-11 pr-10 pl-9 text-base sm:h-9 sm:text-sm [&::-webkit-search-cancel-button]:appearance-none"
                        id={searchInputId}
                        onChange={(event: ChangeEvent<HTMLInputElement>) => onQueryChange(event.target.value)}
                        onKeyDown={handleKeyDown}
                        placeholder="Search by name, category or app"
                        ref={searchInputRef}
                        type="search"
                        value={query}
                    />

                    {!query && (
                        <kbd
                            aria-hidden="true"
                            className="pointer-events-none absolute top-1/2 right-2 hidden -translate-y-1/2 rounded border border-stroke-neutral-secondary px-1.5 font-sans text-xs leading-5 text-content-neutral-secondary sm:block"
                        >
                            /
                        </kbd>
                    )}

                    {query && (
                        <button
                            aria-label="Clear search"
                            className="absolute top-1/2 right-1.5 flex size-7 -translate-y-1/2 items-center justify-center rounded text-content-neutral-secondary hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none"
                            onClick={onClearQuery}
                            type="button"
                        >
                            <XIcon className="size-4" />
                        </button>
                    )}
                </div>
            )}
        </header>
    );
};

export default ProjectTemplatesHeader;
