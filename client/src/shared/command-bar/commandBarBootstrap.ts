import {createCommandSource} from '@/shared/command-bar/sources/createCommandSource';
import {resourceCommandSource} from '@/shared/command-bar/sources/resourceCommandSource';
import {registerCommandSource} from '@/shared/command-bar/useCommandSourceRegistry';

export function bootstrapCommandBar(): void {
    registerCommandSource(resourceCommandSource);
    registerCommandSource(createCommandSource);
}
