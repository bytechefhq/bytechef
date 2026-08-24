import {
    type ActionCommandI,
    type CommandActionType,
    type CommandContextI,
    type CommandRunContextI,
} from '@/shared/command-bar/types';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {type NavigateFunction} from 'react-router-dom';

export interface ExecuteCommandOptionsI {
    closePalette: () => void;
    context: CommandContextI;
    navigate: NavigateFunction;
    onError: (error: unknown) => void;
    recordRecent: (command: ActionCommandI) => void;
}

async function runAction(
    action: CommandActionType,
    runContext: CommandRunContextI,
    navigatedPathname: string | undefined
): Promise<void> {
    switch (action.type) {
        case 'callback':
            await action.run(runContext);

            return;
        case 'intent':
            useCommandIntentStore.getState().publish(action.key, action.payload, navigatedPathname);

            return;
        case 'navigate':
            await runContext.navigate(action.to);

            return;
    }
}

export async function executeCommand(command: ActionCommandI, options: ExecuteCommandOptionsI): Promise<void> {
    const {closePalette, context, navigate, onError, recordRecent} = options;

    const runContext: CommandRunContextI = {command, context, navigate};

    try {
        closePalette();

        let navigatedPathname: string | undefined;

        for (const action of command.actions) {
            await runAction(action, runContext, navigatedPathname);

            if (action.type === 'navigate') {
                navigatedPathname = action.to;
            }
        }

        recordRecent(command);
    } catch (error) {
        onError(error);
    }
}
