import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI, type CommandType} from '@/shared/command-bar/types';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {useRegisterCommands} from '@/shared/command-bar/useRegisterCommands';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

const context: CommandContextI = {
    edition: undefined,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/',
    platformMode: PlatformType.AUTOMATION,
};

const commands: CommandType[] = [{actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'}];

const commandsFor = (id: string): CommandType[] => [{actions: [{to: `/${id}`, type: 'navigate'}], id, title: id}];

describe('useRegisterCommands', () => {
    beforeEach(() => {
        useCommandSourceRegistry.getState().reset();
    });

    it('registers on mount', () => {
        renderHook(() => useRegisterCommands(commands));

        expect(useCommandSourceRegistry.getState().sources).toHaveLength(1);
    });

    it('unregisters on unmount', () => {
        const {unmount} = renderHook(() => useRegisterCommands(commands));

        unmount();

        expect(useCommandSourceRegistry.getState().sources).toHaveLength(0);
    });

    it('does not re-register while the commands keep their identity', () => {
        const {rerender} = renderHook(() => useRegisterCommands(commands));

        const registeredSource = useCommandSourceRegistry.getState().sources[0];

        rerender();
        rerender();

        expect(useCommandSourceRegistry.getState().sources).toEqual([registeredSource]);
    });

    it('replaces its registered source when the commands change', () => {
        const {rerender} = renderHook(({registered}) => useRegisterCommands(registered), {
            initialProps: {registered: commandsFor('first')},
        });

        rerender({registered: commandsFor('second')});
        rerender({registered: commandsFor('third')});

        expect(useCommandSourceRegistry.getState().sources).toHaveLength(1);

        const collectedCommands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(collectedCommands.map((collectedCommand) => collectedCommand.id)).toEqual(['third']);
    });

    it('keeps the sources of two mounted hooks apart', () => {
        renderHook(() => useRegisterCommands(commandsFor('first')));
        renderHook(() => useRegisterCommands(commandsFor('second')));

        const collectedCommands = collectCommands(useCommandSourceRegistry.getState().sources, context);

        expect(collectedCommands.map((collectedCommand) => collectedCommand.id)).toEqual(['first', 'second']);
    });
});
