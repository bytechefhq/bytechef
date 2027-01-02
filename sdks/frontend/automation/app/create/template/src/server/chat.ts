import type {ChatRouteOptionsI} from '@bytechef/app/tanstack-start';

import {authOptions} from './bytechef';

export const chatOptions: ChatRouteOptionsI = {agents: [], appUrl: authOptions.appUrl};
