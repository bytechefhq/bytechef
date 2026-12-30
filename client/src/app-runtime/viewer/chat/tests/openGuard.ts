import type {EarlyInputGuardI} from '../../useEarlyInputGuard';

export const OPEN_GUARD: EarlyInputGuardI = {
    hasMouseMoved: () => true,
    ignoreKeys: () => undefined,
    refuseEarlyInput: () => false,
    restart: () => undefined,
};
