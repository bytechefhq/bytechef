import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandContextI} from '@/shared/command-bar/types';

export function whenInAutomation(
    available?: (context: CommandContextI) => boolean
): (context: CommandContextI) => boolean {
    return (context) => context.platformMode === PlatformType.AUTOMATION && (available?.(context) ?? true);
}
