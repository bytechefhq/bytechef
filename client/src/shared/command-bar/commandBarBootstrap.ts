import {createCommandSource} from '@/shared/command-bar/sources/createCommandSource';
import {embeddedResourceCommandSource} from '@/shared/command-bar/sources/embeddedResourceCommandSource';
import {resourceCommandSource} from '@/shared/command-bar/sources/resourceCommandSource';
import {registerCommandSource} from '@/shared/command-bar/useCommandSourceRegistry';

export function bootstrapCommandBar(): void {
    registerCommandSource(resourceCommandSource);
    registerCommandSource(embeddedResourceCommandSource);
    registerCommandSource(createCommandSource);
}
