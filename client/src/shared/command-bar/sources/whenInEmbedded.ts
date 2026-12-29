import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI} from '@/shared/command-bar/types';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';

export function whenInEmbedded(
    available?: (context: CommandContextI) => boolean
): (context: CommandContextI) => boolean {
    return (context) =>
        context.platformMode === PlatformType.EMBEDDED &&
        context.edition === EditionType.EE &&
        (available?.(context) ?? true);
}
