import {NavigationType} from '@/shared/navigation/automationNavigation';

export const REDESIGNED_EMBEDDED_LIST_HREFS: Record<string, string> = {
    '/embedded/app-events': '/embedded/app-events2',
    '/embedded/automations': '/embedded/automations2',
    '/embedded/configurations': '/embedded/configurations2',
    '/embedded/connected-users': '/embedded/connected-users2',
    '/embedded/connections': '/embedded/connections2',
    '/embedded/external-invocations': '/embedded/external-invocations2',
    '/embedded/integrations': '/embedded/integrations2',
    '/embedded/mcp-servers': '/embedded/mcp-servers2',
    '/embedded/trigger-subscriptions': '/embedded/trigger-subscriptions2',
    '/embedded/workflow-executions': '/embedded/workflow-executions2',
};

export const toRedesignedEmbeddedListPath = (path: string): string => REDESIGNED_EMBEDDED_LIST_HREFS[path] ?? path;

export const toRedesignedEmbeddedNavigation = (
    navigation: NavigationType[],
    redesignedListsEnabled: boolean
): NavigationType[] =>
    redesignedListsEnabled
        ? navigation.map((navItem) =>
              REDESIGNED_EMBEDDED_LIST_HREFS[navItem.href]
                  ? {...navItem, href: REDESIGNED_EMBEDDED_LIST_HREFS[navItem.href]}
                  : navItem
          )
        : navigation;
