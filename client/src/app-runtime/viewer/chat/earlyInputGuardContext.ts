import {createContext} from 'react';

import type {EarlyInputGuardI} from '../useEarlyInputGuard';

export const EarlyInputGuardContext = createContext<EarlyInputGuardI | undefined>(undefined);
