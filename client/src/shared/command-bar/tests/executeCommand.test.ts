import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {executeCommand} from '@/shared/command-bar/executeCommand';
import {type ActionCommandI, type CommandContextI} from '@/shared/command-bar/types';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const context: CommandContextI = {
    edition: EditionType.EE,
    isFeatureEnabled: () => true,
    knowledgeBaseEnabled: true,
    pathname: '/',
    platformMode: PlatformType.AUTOMATION,
};

const options = () => ({
    closePalette: vi.fn(),
    context,
    navigate: vi.fn(),
    onError: vi.fn(),
    recordRecent: vi.fn(),
});

describe('executeCommand', () => {
    beforeEach(() => {
        useCommandIntentStore.getState().reset();
    });

    it('closes the palette before running the first action', async () => {
        const order: string[] = [];
        const commandOptions = options();

        commandOptions.closePalette.mockImplementation(() => order.push('close'));
        commandOptions.navigate.mockImplementation(() => order.push('navigate'));

        const command: ActionCommandI = {actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'};

        await executeCommand(command, commandOptions);

        expect(order).toEqual(['close', 'navigate']);
    });

    it('runs actions in order, awaiting each', async () => {
        const order: string[] = [];
        const commandOptions = options();

        const command: ActionCommandI = {
            actions: [
                {
                    run: async () => {
                        await Promise.resolve();

                        order.push('first');
                    },
                    type: 'callback',
                },
                {run: () => void order.push('second'), type: 'callback'},
            ],
            id: 'a',
            title: 'A',
        };

        await executeCommand(command, commandOptions);

        expect(order).toEqual(['first', 'second']);
    });

    it('publishes an intent action', async () => {
        const command: ActionCommandI = {
            actions: [{key: 'project.create', payload: {id: 7}, type: 'intent'}],
            id: 'a',
            title: 'A',
        };

        await executeCommand(command, options());

        expect(useCommandIntentStore.getState().intent).toEqual({
            key: 'project.create',
            pathname: undefined,
            payload: {id: 7},
        });
    });

    it('ties an intent to the page the command navigated to', async () => {
        const command: ActionCommandI = {
            actions: [
                {to: '/automation/projects', type: 'navigate'},
                {key: 'project.create', type: 'intent'},
            ],
            id: 'create.project',
            title: 'Create project',
        };

        await executeCommand(command, options());

        expect(useCommandIntentStore.getState().intent?.pathname).toBe('/automation/projects');
    });

    it('stops at the first failing action and reports it', async () => {
        const commandOptions = options();
        const never = vi.fn();

        const command: ActionCommandI = {
            actions: [
                {
                    run: () => {
                        throw new Error('boom');
                    },
                    type: 'callback',
                },
                {run: never, type: 'callback'},
            ],
            id: 'a',
            title: 'A',
        };

        await executeCommand(command, commandOptions);

        expect(never).not.toHaveBeenCalled();
        expect(commandOptions.onError).toHaveBeenCalledWith(expect.any(Error));
    });

    it('does not record a failed command in recents', async () => {
        const commandOptions = options();

        const command: ActionCommandI = {
            actions: [
                {
                    run: () => {
                        throw new Error('boom');
                    },
                    type: 'callback',
                },
            ],
            id: 'a',
            title: 'A',
        };

        await executeCommand(command, commandOptions);

        expect(commandOptions.recordRecent).not.toHaveBeenCalled();
    });

    it('records a successful command in recents', async () => {
        const commandOptions = options();

        const command: ActionCommandI = {actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'};

        await executeCommand(command, commandOptions);

        expect(commandOptions.recordRecent).toHaveBeenCalledWith(command);
    });

    it('reports a failure to record the recent instead of rejecting', async () => {
        const commandOptions = options();

        commandOptions.recordRecent.mockImplementation(() => {
            throw new Error('storage full');
        });

        const command: ActionCommandI = {actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'};

        await expect(executeCommand(command, commandOptions)).resolves.toBeUndefined();

        expect(commandOptions.onError).toHaveBeenCalledWith(expect.objectContaining({message: 'storage full'}));
    });
});
