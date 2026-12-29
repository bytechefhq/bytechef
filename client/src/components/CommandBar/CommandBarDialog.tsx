import Button from '@/components/Button/Button';
import {Dialog, DialogClose, DialogContent, DialogMain, DialogTitle} from '@/components/Dialog';
import LoadingIcon from '@/components/LoadingIcon';
import {
    Command,
    CommandEmpty,
    CommandGroup,
    CommandInput,
    CommandItem,
    CommandList,
    CommandShortcut,
} from '@/components/ui/command';
import {executeCommand} from '@/shared/command-bar/executeCommand';
import {getOriginCommandId} from '@/shared/command-bar/getOriginCommandId';
import {reportCommandError} from '@/shared/command-bar/reportCommandError';
import {formatShortcut, isMacPlatform} from '@/shared/command-bar/shortcuts';
import {type ActionCommandI, type CommandType} from '@/shared/command-bar/types';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandContext} from '@/shared/command-bar/useCommandContext';
import {useCommandRecentsStore} from '@/shared/command-bar/useCommandRecentsStore';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {useResolvedChildren} from '@/shared/command-bar/useResolvedChildren';
import {useRootSearch} from '@/shared/command-bar/useRootSearch';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {defaultFilter} from 'cmdk';
import {ArrowRightIcon, XIcon} from 'lucide-react';
import {type KeyboardEvent as ReactKeyboardEvent, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

const UNGROUPED = 'Commands';

const MIN_SEARCH_RESULT_SCORE = 0.0001;

const GROUP_ORDER = [
    'Node',
    'Workflow Editor',
    'Projects',
    'Integrations',
    'Automations',
    'Workflows',
    'Agents',
    'Data Syncs',
    'Connections',
    'Data Tables',
    'Deployments',
    'API Platform',
    'Knowledge Base',
    'Files',
    UNGROUPED,
    'Navigation',
];

const NO_COMMANDS: CommandType[] = [];

function compareGroups(first: string, second: string): number {
    const firstIndex = GROUP_ORDER.indexOf(first);
    const secondIndex = GROUP_ORDER.indexOf(second);

    return (
        (firstIndex === -1 ? GROUP_ORDER.indexOf(UNGROUPED) : firstIndex) -
        (secondIndex === -1 ? GROUP_ORDER.indexOf(UNGROUPED) : secondIndex)
    );
}

function getSearchResultValuePrefix(query: string): string {
    return `search:${query}:`;
}

function filterByKeywords(value: string, search: string, keywords?: string[]): number {
    const score = defaultFilter(keywords?.join(' ') ?? '', search);

    return value.startsWith(getSearchResultValuePrefix(search)) ? Math.max(score, MIN_SEARCH_RESULT_SCORE) : score;
}

function getSearchKeywords(command: CommandType): string[] {
    return [command.title, ...(command.subtitle ? [command.subtitle] : []), ...(command.keywords ?? [])];
}

const SearchingIndicator = () => (
    <span
        aria-label="Searching"
        className="pointer-events-none absolute inset-0 flex items-center justify-center"
        role="status"
    >
        <LoadingIcon className="m-0 size-5 text-muted-foreground" />
    </span>
);

const CommandBarDialog = () => {
    const [selectedValue, setSelectedValue] = useState('');

    const commandRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const selectionMovedRef = useRef(false);

    const navigate = useNavigate();

    const open = useCommandBarStore((state) => state.open);
    const popCommand = useCommandBarStore((state) => state.popCommand);
    const pushCommand = useCommandBarStore((state) => state.pushCommand);
    const query = useCommandBarStore((state) => state.query);
    const setOpen = useCommandBarStore((state) => state.setOpen);
    const setQuery = useCommandBarStore((state) => state.setQuery);
    const stack = useCommandBarStore((state) => state.stack);

    const sources = useCommandSourceRegistry((state) => state.sources);
    const addRecent = useCommandRecentsStore((state) => state.addRecent);
    const recentsByUserId = useCommandRecentsStore((state) => state.recentsByUserId);
    const userId = useAuthenticationStore((state) => state.account?.id);

    const context = useCommandContext();

    const isMac = useMemo(() => isMacPlatform(), []);

    const activeCommand = stack.at(-1);

    const rootSearch = useRootSearch(sources, context);

    const {
        children: resolvedChildren,
        failed,
        isBelowMinimum,
        isLoading,
        minQueryLength,
        resolvedQuery = '',
    } = useResolvedChildren(activeCommand?.children ?? rootSearch, query);

    const searchResults = activeCommand ? NO_COMMANDS : resolvedChildren;
    const isSearchPending = isLoading || (query.trim().length >= minQueryLength && resolvedQuery !== query);

    const commands = useMemo(() => collectCommands(sources, context), [context, sources]);

    const recentCommands = useMemo<ActionCommandI[]>(() => {
        if (!userId) {
            return [];
        }

        const commandsById = new Map(commands.map((command) => [command.id, command]));

        const searchResultIds = new Set(searchResults.map((searchResult) => searchResult.id));

        return (recentsByUserId[String(userId)] ?? [])
            .filter((recent) => !searchResultIds.has(recent.id))
            .filter((recent) => commandsById.has(recent.id) || commandsById.has(getOriginCommandId(recent.id)))
            .map((recent) => ({
                actions: recent.actions,
                icon: commandsById.get(recent.id)?.icon ?? commandsById.get(getOriginCommandId(recent.id))?.icon,
                id: recent.id,
                title: recent.title,
            }));
    }, [commands, recentsByUserId, searchResults, userId]);

    const groupedCommands = useMemo(() => {
        const groups = new Map<string, {command: CommandType; value: string}[]>();

        const entries = [
            ...searchResults.map((command) => ({
                command,
                value: `${getSearchResultValuePrefix(resolvedQuery)}${command.id}`,
            })),
            ...commands.map((command) => ({command, value: command.id})),
        ];

        for (const entry of entries) {
            const group = entry.command.group || UNGROUPED;

            groups.set(group, [...(groups.get(group) ?? []), entry]);
        }

        return [...groups.entries()].sort(([first], [second]) => compareGroups(first, second));
    }, [commands, resolvedQuery, searchResults]);

    const handleSelect = useCallback(
        (command: CommandType) => {
            if (command.children) {
                pushCommand(command);

                return;
            }

            executeCommand(command, {
                closePalette: () => setOpen(false),
                context,
                navigate,
                onError: (error) => reportCommandError(command, error),
                recordRecent: (executed) => {
                    if (userId) {
                        addRecent(String(userId), executed);
                    }
                },
            }).catch((error: unknown) => console.error(`Command "${command.id}" failed.`, error));
        },
        [addRecent, context, navigate, pushCommand, setOpen, userId]
    );

    const handleKeyDown = useCallback(
        (event: ReactKeyboardEvent<HTMLInputElement>) => {
            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                selectionMovedRef.current = true;
            }

            if (event.key === 'Backspace' && query === '' && stack.length > 0) {
                event.preventDefault();

                popCommand();
            }
        },
        [popCommand, query, stack.length]
    );

    const handleQueryChange = useCallback(
        (value: string) => {
            selectionMovedRef.current = false;

            setQuery(value);
        },
        [setQuery]
    );

    const handleEscapeKeyDown = useCallback(
        (event: KeyboardEvent) => {
            if (stack.length > 0) {
                event.preventDefault();

                popCommand();
            }
        },
        [popCommand, stack.length]
    );

    const renderCommandItem = useCallback(
        (command: CommandType, value: string = command.id) => {
            const Icon = command.icon || ArrowRightIcon;

            return (
                <CommandItem
                    key={value}
                    keywords={getSearchKeywords(command)}
                    onSelect={() => handleSelect(command)}
                    value={value}
                >
                    <Icon className="mr-2 size-4" />

                    <span className="min-w-0 truncate">{command.title}</span>

                    {command.subtitle && (
                        <span className="ml-2 min-w-0 shrink-99999 truncate text-xs text-muted-foreground">
                            {command.subtitle}
                        </span>
                    )}

                    {command.actions && command.shortcut && (
                        <CommandShortcut className="shrink-0 pl-2 whitespace-nowrap">
                            {formatShortcut(command.shortcut, isMac)}
                        </CommandShortcut>
                    )}
                </CommandItem>
            );
        },
        [handleSelect, isMac]
    );

    const childrenStatus = useMemo(() => {
        if (isBelowMinimum) {
            return `Type at least ${minQueryLength} characters to search...`;
        }

        if (isSearchPending || resolvedChildren.length > 0) {
            return undefined;
        }

        return failed ? 'Search failed. Try again.' : 'No results found.';
    }, [failed, isBelowMinimum, isSearchPending, minQueryLength, resolvedChildren.length]);

    useEffect(() => {
        inputRef.current?.focus();
    }, [activeCommand]);

    useEffect(() => {
        if (searchResults.length === 0) {
            return;
        }

        const animationFrameId = requestAnimationFrame(() => {
            const firstItem = commandRef.current?.querySelector('[cmdk-item]');

            if (!firstItem || selectionMovedRef.current) {
                return;
            }

            setSelectedValue(firstItem.getAttribute('data-value') ?? '');

            firstItem.closest('[cmdk-group]')?.scrollIntoView({block: 'nearest'});
        });

        return () => cancelAnimationFrame(animationFrameId);
    }, [searchResults]);

    return (
        <Dialog onOpenChange={setOpen} open={open}>
            <DialogContent aria-describedby={undefined} onEscapeKeyDown={handleEscapeKeyDown}>
                <DialogMain className="relative overflow-hidden">
                    <DialogTitle className="sr-only">Command Palette</DialogTitle>

                    <Command
                        className="pb-2 **:data-[slot=command-input-wrapper]:h-12 **:data-[slot=command-input-wrapper]:pr-16 [&_[cmdk-group-heading]]:px-2 [&_[cmdk-group-heading]]:font-medium [&_[cmdk-group-heading]]:text-muted-foreground [&_[cmdk-group]]:px-2 [&_[cmdk-group]:not([hidden])_~[cmdk-group]]:pt-0 [&_[cmdk-input-wrapper]_svg]:h-5 [&_[cmdk-input-wrapper]_svg]:w-5 [&_[cmdk-input]]:h-12 [&_[cmdk-item]]:px-2 [&_[cmdk-item]]:py-3 [&_[cmdk-item]_svg]:h-5 [&_[cmdk-item]_svg]:w-5"
                        filter={filterByKeywords}
                        onValueChange={setSelectedValue}
                        ref={commandRef}
                        shouldFilter={!activeCommand}
                        value={selectedValue}
                    >
                        <CommandInput
                            className="border-none ring-0"
                            onKeyDown={handleKeyDown}
                            onValueChange={handleQueryChange}
                            placeholder={(activeCommand?.children ?? rootSearch).placeholder}
                            ref={inputRef}
                            value={query}
                        />

                        <div className="relative">
                            <CommandList
                                className={twMerge('min-h-[300px] transition-opacity', isSearchPending && 'opacity-50')}
                            >
                                {activeCommand && childrenStatus && <CommandEmpty>{childrenStatus}</CommandEmpty>}

                                {activeCommand && !childrenStatus && resolvedChildren.length > 0 && (
                                    <CommandGroup heading={activeCommand.title}>
                                        {resolvedChildren.map((command) => renderCommandItem(command))}
                                    </CommandGroup>
                                )}

                                {!activeCommand && (
                                    <>
                                        {!isSearchPending && (
                                            <CommandEmpty>
                                                {failed ? 'Search failed. Try again.' : 'No results found.'}
                                            </CommandEmpty>
                                        )}

                                        {recentCommands.length > 0 && (
                                            <CommandGroup heading="Recent">
                                                {recentCommands.map((command) =>
                                                    renderCommandItem(command, `recent:${command.id}`)
                                                )}
                                            </CommandGroup>
                                        )}

                                        {groupedCommands.map(([group, groupCommands]) => (
                                            <CommandGroup heading={group} key={group}>
                                                {groupCommands.map(({command, value}) =>
                                                    renderCommandItem(command, value)
                                                )}
                                            </CommandGroup>
                                        ))}
                                    </>
                                )}
                            </CommandList>

                            {isSearchPending && <SearchingIndicator />}
                        </div>
                    </Command>

                    <DialogClose asChild>
                        <Button
                            aria-label="Close"
                            className="absolute top-3 right-3"
                            icon={<XIcon />}
                            size="iconXs"
                            variant="ghost"
                        />
                    </DialogClose>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default CommandBarDialog;
