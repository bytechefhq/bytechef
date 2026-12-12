import Button from '@/components/Button/Button';
import {Dialog, DialogClose, DialogContent, DialogMain, DialogTitle} from '@/components/Dialog';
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
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {defaultFilter} from 'cmdk';
import {ArrowRightIcon, XIcon} from 'lucide-react';
import {type KeyboardEvent as ReactKeyboardEvent, useCallback, useEffect, useMemo, useRef} from 'react';
import {useNavigate} from 'react-router-dom';

const UNGROUPED = 'Commands';

const GROUP_ORDER = [
    'Node',
    'Workflow Editor',
    'Workflows',
    'Projects',
    'Connections',
    'Data Tables',
    'Deployments',
    'API Platform',
    'Knowledge Base',
    UNGROUPED,
    'Navigation',
];

function compareGroups(first: string, second: string): number {
    const firstIndex = GROUP_ORDER.indexOf(first);
    const secondIndex = GROUP_ORDER.indexOf(second);

    return (
        (firstIndex === -1 ? GROUP_ORDER.indexOf(UNGROUPED) : firstIndex) -
        (secondIndex === -1 ? GROUP_ORDER.indexOf(UNGROUPED) : secondIndex)
    );
}

function filterByKeywords(value: string, search: string, keywords?: string[]): number {
    return defaultFilter(keywords?.join(' ') ?? '', search);
}

function getSearchKeywords(command: CommandType): string[] {
    return [command.title, ...(command.subtitle ? [command.subtitle] : []), ...(command.keywords ?? [])];
}

const CommandBarDialog = () => {
    const inputRef = useRef<HTMLInputElement>(null);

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

    const {
        children: resolvedChildren,
        failed,
        isBelowMinimum,
        isLoading,
        minQueryLength,
    } = useResolvedChildren(activeCommand?.children, query);

    const commands = useMemo(() => collectCommands(sources, context), [context, sources]);

    const recentCommands = useMemo<ActionCommandI[]>(() => {
        if (!userId) {
            return [];
        }

        const commandsById = new Map(commands.map((command) => [command.id, command]));

        return (recentsByUserId[String(userId)] ?? [])
            .filter((recent) => commandsById.has(recent.id) || commandsById.has(getOriginCommandId(recent.id)))
            .map((recent) => ({
                actions: recent.actions,
                icon: commandsById.get(recent.id)?.icon ?? commandsById.get(getOriginCommandId(recent.id))?.icon,
                id: recent.id,
                title: recent.title,
            }));
    }, [commands, recentsByUserId, userId]);

    const groupedCommands = useMemo(() => {
        const groups = new Map<string, CommandType[]>();

        for (const command of commands) {
            const group = command.group || UNGROUPED;

            groups.set(group, [...(groups.get(group) ?? []), command]);
        }

        return [...groups.entries()].sort(([first], [second]) => compareGroups(first, second));
    }, [commands]);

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
            if (event.key === 'Backspace' && query === '' && stack.length > 0) {
                event.preventDefault();

                popCommand();
            }
        },
        [popCommand, query, stack.length]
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

    const childrenStatusMessage = useMemo(() => {
        if (isBelowMinimum) {
            return `Type at least ${minQueryLength} characters to search...`;
        }

        if (resolvedChildren.length > 0) {
            return undefined;
        }

        if (isLoading) {
            return 'Searching...';
        }

        return failed ? 'Search failed. Try again.' : 'No results found.';
    }, [failed, isBelowMinimum, isLoading, minQueryLength, resolvedChildren.length]);

    useEffect(() => {
        inputRef.current?.focus();
    }, [activeCommand]);

    return (
        <Dialog onOpenChange={setOpen} open={open}>
            <DialogContent aria-describedby={undefined} onEscapeKeyDown={handleEscapeKeyDown}>
                <DialogMain className="relative overflow-hidden">
                    <DialogTitle className="sr-only">Command Palette</DialogTitle>

                    <Command
                        className="pb-2 **:data-[slot=command-input-wrapper]:h-12 **:data-[slot=command-input-wrapper]:pr-10 [&_[cmdk-group-heading]]:px-2 [&_[cmdk-group-heading]]:font-medium [&_[cmdk-group-heading]]:text-muted-foreground [&_[cmdk-group]]:px-2 [&_[cmdk-group]:not([hidden])_~[cmdk-group]]:pt-0 [&_[cmdk-input-wrapper]_svg]:h-5 [&_[cmdk-input-wrapper]_svg]:w-5 [&_[cmdk-input]]:h-12 [&_[cmdk-item]]:px-2 [&_[cmdk-item]]:py-3 [&_[cmdk-item]_svg]:h-5 [&_[cmdk-item]_svg]:w-5"
                        filter={filterByKeywords}
                        shouldFilter={!activeCommand}
                    >
                        <CommandInput
                            className="border-none ring-0"
                            onKeyDown={handleKeyDown}
                            onValueChange={setQuery}
                            placeholder={
                                activeCommand ? activeCommand.children.placeholder : 'Type a command or search...'
                            }
                            ref={inputRef}
                            value={query}
                        />

                        <CommandList>
                            {activeCommand && childrenStatusMessage && (
                                <CommandEmpty>{childrenStatusMessage}</CommandEmpty>
                            )}

                            {activeCommand && !childrenStatusMessage && (
                                <CommandGroup heading={activeCommand.title}>
                                    {resolvedChildren.map((command) => renderCommandItem(command))}
                                </CommandGroup>
                            )}

                            {!activeCommand && (
                                <>
                                    <CommandEmpty>No results found.</CommandEmpty>

                                    {recentCommands.length > 0 && (
                                        <CommandGroup heading="Recent">
                                            {recentCommands.map((command) =>
                                                renderCommandItem(command, `recent:${command.id}`)
                                            )}
                                        </CommandGroup>
                                    )}

                                    {groupedCommands.map(([group, groupCommands]) => (
                                        <CommandGroup heading={group} key={group}>
                                            {groupCommands.map((command) => renderCommandItem(command))}
                                        </CommandGroup>
                                    ))}
                                </>
                            )}
                        </CommandList>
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
