import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type ActionCommandI, type CommandContextI, type CommandType} from '@/shared/command-bar/types';
import {
    collectCommands,
    registerCommandSource,
    useCommandSourceRegistry,
} from '@/shared/command-bar/useCommandSourceRegistry';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/automation/projects',
    platformMode: PlatformType.AUTOMATION,
};

const command = (id: string, overrides: Partial<ActionCommandI> = {}): ActionCommandI => ({
    actions: [{to: `/${id}`, type: 'navigate'}],
    id,
    title: id,
    ...overrides,
});

const commandWithBothActionsAndChildren = {
    ...command('a'),
    children: {placeholder: 'Search...', resolve: async () => []},
} as unknown as CommandType;

const commandWithoutActionsOrChildren = {id: 'a', title: 'a'} as unknown as CommandType;

describe('useCommandSourceRegistry', () => {
    beforeEach(() => {
        useCommandSourceRegistry.getState().reset();
    });

    afterEach(() => {
        vi.unstubAllEnvs();

        vi.restoreAllMocks();
    });

    it('collects commands from every registered source', () => {
        registerCommandSource({getCommands: () => [command('a')], id: 'first'});
        registerCommandSource({getCommands: () => [command('b')], id: 'second'});

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands.map((collected) => collected.id)).toEqual(['a', 'b']);
    });

    it('unregisters through the returned callback', () => {
        registerCommandSource({getCommands: () => [command('a')], id: 'first'});
        const unregisterSecond = registerCommandSource({getCommands: () => [command('b')], id: 'second'});
        registerCommandSource({getCommands: () => [command('c')], id: 'third'});

        unregisterSecond();

        expect(useCommandSourceRegistry.getState().sources.map((registeredSource) => registeredSource.id)).toEqual([
            'first',
            'third',
        ]);
    });

    it('replaces a source registered again under the same id', () => {
        registerCommandSource({getCommands: () => [command('a')], id: 'first'});
        registerCommandSource({getCommands: () => [command('b')], id: 'first'});

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(useCommandSourceRegistry.getState().sources).toHaveLength(1);
        expect(commands.map((collected) => collected.id)).toEqual(['b']);
    });

    it('passes the context to each source', () => {
        const getCommands = vi.fn().mockReturnValue([]);

        registerCommandSource({getCommands, id: 'first'});

        collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(getCommands).toHaveBeenCalledWith(context);
    });

    it('drops commands whose when predicate is false', () => {
        registerCommandSource({
            getCommands: () => [command('a', {when: () => false}), command('b')],
            id: 'first',
        });

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands.map((collected) => collected.id)).toEqual(['b']);
    });

    it('keeps the last registration and warns when two commands share an id', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});

        registerCommandSource({getCommands: () => [command('a', {title: 'first'})], id: 'first'});
        registerCommandSource({getCommands: () => [command('a', {title: 'second'})], id: 'second'});

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands).toHaveLength(1);
        expect(commands[0].title).toBe('second');
        expect(warn).toHaveBeenCalledWith(expect.stringContaining('"a"'));
    });

    it('keeps the other sources when one source throws', () => {
        const error = vi.spyOn(console, 'error').mockImplementation(() => {});

        registerCommandSource({
            getCommands: () => {
                throw new Error('boom');
            },
            id: 'broken',
        });
        registerCommandSource({getCommands: () => [command('b')], id: 'second'});

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands.map((collected) => collected.id)).toEqual(['b']);
        expect(error).toHaveBeenCalledWith(expect.stringContaining('broken'), expect.any(Error));
    });

    it('hides only the command whose when predicate throws', () => {
        const error = vi.spyOn(console, 'error').mockImplementation(() => {});

        registerCommandSource({
            getCommands: () => [
                command('a', {
                    when: () => {
                        throw new Error('boom');
                    },
                }),
                command('b'),
            ],
            id: 'first',
        });

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands.map((collected) => collected.id)).toEqual(['b']);
        expect(error).toHaveBeenCalledWith(expect.stringContaining('"a"'), expect.any(Error));
    });

    it('rejects a command declaring both actions and children in development', () => {
        registerCommandSource({getCommands: () => [commandWithBothActionsAndChildren], id: 'first'});

        expect(() => collectCommands(useCommandSourceRegistry.getState().sources, context)).toThrow(/exactly one of/);
    });

    it('rejects a command declaring neither actions nor children in development', () => {
        registerCommandSource({getCommands: () => [commandWithoutActionsOrChildren], id: 'first'});

        expect(() => collectCommands(useCommandSourceRegistry.getState().sources, context)).toThrow(/exactly one of/);
    });

    it('logs and drops a malformed command in production', () => {
        vi.stubEnv('DEV', false);

        const error = vi.spyOn(console, 'error').mockImplementation(() => {});

        registerCommandSource({
            getCommands: () => [commandWithBothActionsAndChildren, command('b')],
            id: 'first',
        });

        const commands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(commands.map((collected) => collected.id)).toEqual(['b']);
        expect(error).toHaveBeenCalledWith(expect.stringContaining('exactly one of'));
    });
});
