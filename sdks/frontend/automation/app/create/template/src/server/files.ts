import type {FileRouteOptionsI} from '@bytechef/app/tanstack-start';

import {authOptions} from './bytechef';

export const fileOptions: FileRouteOptionsI = {appUrl: authOptions.appUrl, columns: []};
