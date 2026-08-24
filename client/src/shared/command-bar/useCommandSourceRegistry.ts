import {type CommandContextI, type CommandSourceI, type CommandType} from '@/shared/command-bar/types';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface CommandSourceRegistryStateI {
    register: (source: CommandSourceI) => () => void;
    reset: () => void;
    sources: CommandSourceI[];
}

export const useCommandSourceRegistry = create<CommandSourceRegistryStateI>()(
    devtools((set) => ({
        register: (source: CommandSourceI) => {
            set((state) => ({
                sources: [...state.sources.filter((registeredSource) => registeredSource.id !== source.id), source],
            }));

            return () => {
                set((state) => ({
                    sources: state.sources.filter((registeredSource) => registeredSource !== source),
                }));
            };
        },
        reset: () => set(() => ({sources: []})),
        sources: [],
    }))
);

export function registerCommandSource(source: CommandSourceI): () => void {
    return useCommandSourceRegistry.getState().register(source);
}

function isCommandShapeValid(command: CommandType): boolean {
    const hasActions = (command.actions ?? []).length > 0;
    const hasChildren = command.children !== undefined;

    if (hasActions === hasChildren) {
        const message = `Command "${command.id}" must declare exactly one of "actions" or "children".`;

        if (import.meta.env.DEV) {
            throw new Error(message);
        }

        console.error(message);

        return false;
    }

    return true;
}

function getSourceCommands(source: CommandSourceI, context: CommandContextI): CommandType[] {
    try {
        return source.getCommands(context);
    } catch (error) {
        console.error(`Command source "${source.id}" failed to provide commands.`, error);

        return [];
    }
}

function isCommandVisible(command: CommandType, context: CommandContextI): boolean {
    if (!command.when) {
        return true;
    }

    try {
        return command.when(context);
    } catch (error) {
        console.error(`Visibility check of command "${command.id}" failed.`, error);

        return false;
    }
}

export function collectCommands(sources: CommandSourceI[], context: CommandContextI): CommandType[] {
    const commandsById = new Map<string, CommandType>();

    for (const source of sources) {
        for (const command of getSourceCommands(source, context)) {
            if (!isCommandShapeValid(command) || !isCommandVisible(command, context)) {
                continue;
            }

            if (commandsById.has(command.id)) {
                console.warn(`Duplicate command id "${command.id}"; the last registration wins.`);
            }

            commandsById.set(command.id, command);
        }
    }

    return [...commandsById.values()];
}
