import {type ActionCommandI} from '@/shared/command-bar/types';
import {toast} from 'sonner';

export function reportCommandError(command: ActionCommandI, error: unknown): void {
    console.error(`Command "${command.id}" failed.`, error);

    toast.error(`"${command.title}" failed`, {
        description: error instanceof Error ? error.message : String(error),
    });
}
