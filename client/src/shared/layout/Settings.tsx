import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import SettingsNavGroup, {SettingsNavGroupItemI} from '@/shared/layout/SettingsNavGroup';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useEffect, useMemo} from 'react';
import {Outlet, useLocation} from 'react-router-dom';

export interface SettingsNavItemI {
    badge?: string;
    href?: string;
    items?: SettingsNavItemI[];
    title: string;
}

const isCurrentHref = (pathname: string, href: string) => {
    if (href.startsWith('/')) {
        return pathname === href || pathname.startsWith(`${href}/`);
    }

    return pathname.endsWith(`/${href}`) || pathname.includes(`/${href}/`);
};

const SETTINGS_PATH_SEGMENT = '/settings/';

const getSettingsPageKey = (href: string | undefined) => {
    if (!href) {
        return href;
    }

    const segmentIndex = href.lastIndexOf(SETTINGS_PATH_SEGMENT);

    return segmentIndex === -1 ? href : href.slice(segmentIndex + SETTINGS_PATH_SEGMENT.length);
};

interface SettingsProps {
    sidebarNavItems: SettingsNavItemI[];
    title?: string;
}

// Matched on whole path segments rather than a bare substring: `users` is a substring of
// `workspace-users`, so on the workspace page both the workspace and the organization entry lit up
// at once. A nested route still counts as inside its nav item, which is what the substring match
// was giving us by accident.
export const isNavItemCurrent = (pathname: string, href: string): boolean => {
    const segmentPath = href.startsWith('/') ? href : `/${href}`;

    return pathname === segmentPath || pathname.endsWith(segmentPath) || pathname.includes(`${segmentPath}/`);
};

const TENANT_ADMIN_NAV_ITEM_HREFS = [
    '/automation/settings/workspaces',
    '/embedded/settings/ai/memories',
    'ai-providers',
    'ai/rules',
    'ai/skills',
    'ai/web-search',
    'api-connectors',
    'audit-events',
    'billing',
    'connections',
    'git-configuration',
    'global-custom-roles',
    'identity-providers',
    'notifications',
    'registered-clients',
    'users',
];

export const useVisibleSettingsNavItems = (sidebarNavItems: SettingsNavItemI[]): SettingsNavItemI[] => {
    const billingEnabled = useApplicationInfoStore((state) => state.billing.enabled);
    const edition = useApplicationInfoStore((state) => state.application?.edition);
    const aiHubEnabled = useApplicationInfoStore((state) => state.ai.hub.enabled);
    const isFeatureFlagEnabled = useFeatureFlagsStore();
    const apiKeyViewGranted = useHasEmbeddedScope('API_KEY_VIEW');
    const embeddedMembersViewGranted = useHasEmbeddedScope('EMBEDDED_VIEW', UNION_ENVIRONMENT_ID);
    const embeddedSettingsManageGranted = useHasEmbeddedScope('EMBEDDED_SETTINGS_MANAGE');
    const isTenantAdmin = useIsTenantAdmin();

    const isNavItemVisible = (navItem: SettingsNavItemI) => {
        if (navItem.href === '/embedded/settings/members') {
            return embeddedMembersViewGranted;
        }

        if (navItem.href === '/embedded/settings/api-keys') {
            return apiKeyViewGranted;
        }

        if (
            navItem.href === '/embedded/settings/signing-keys' ||
            navItem.href === '/embedded/settings/trigger-events'
        ) {
            return embeddedSettingsManageGranted;
        }

        const pageKey = getSettingsPageKey(navItem.href);

        if (
            !isTenantAdmin &&
            navItem.href !== undefined &&
            (TENANT_ADMIN_NAV_ITEM_HREFS.includes(navItem.href) ||
                (pageKey !== undefined && TENANT_ADMIN_NAV_ITEM_HREFS.includes(pageKey)))
        ) {
            return false;
        }

        if (pageKey === 'api-connectors') {
            return isFeatureFlagEnabled('ff-207');
        }

        if (pageKey === 'git-configuration') {
            return isFeatureFlagEnabled('ff-1039');
        }

        if (pageKey === 'identity-providers') {
            return isFeatureFlagEnabled('ff-1040');
        }

        if (pageKey === 'ai/hub') {
            return edition === EditionType.EE && aiHubEnabled;
        }

        if (pageKey === 'ai/rules') {
            return edition === EditionType.EE;
        }

        if (pageKey === 'billing') {
            return billingEnabled;
        }

        return true;
    };

    const isHeading = (navItem: SettingsNavItemI) => navItem.href === undefined && navItem.items === undefined;

    return sidebarNavItems
        .filter(isNavItemVisible)
        .map((navItem) => (navItem.items ? {...navItem, items: navItem.items.filter(isNavItemVisible)} : navItem))
        .filter((navItem) => !navItem.items || navItem.items.length > 0)
        .filter(
            (navItem, index, visibleNavItems) =>
                !isHeading(navItem) ||
                (visibleNavItems[index + 1] !== undefined && !isHeading(visibleNavItems[index + 1]))
        );
};

const Settings = ({sidebarNavItems, title = 'Settings'}: SettingsProps) => {
    const location = useLocation();

    const visibleNavItems = useVisibleSettingsNavItems(sidebarNavItems);

    const currentNavItem = useMemo(
        () =>
            sidebarNavItems
                .flatMap((navItem) => navItem.items ?? [navItem])
                .filter((navItem) => navItem.href && isCurrentHref(location.pathname, navItem.href))
                .sort((navItem, otherNavItem) => otherNavItem.href!.length - navItem.href!.length)[0],
        [location.pathname, sidebarNavItems]
    );

    const currentNavItemTitle = currentNavItem?.title;

    useEffect(() => {
        if (currentNavItemTitle) {
            document.title = currentNavItemTitle;
        }
    }, [currentNavItemTitle]);

    return (
        <LayoutContainer
            leftSidebarBody={
                <LeftSidebarNav
                    body={visibleNavItems.map((navItem) => {
                        if (navItem.items) {
                            return (
                                <SettingsNavGroup
                                    isCurrent={(href) => isNavItemCurrent(location.pathname, href)}
                                    items={navItem.items as SettingsNavGroupItemI[]}
                                    key={navItem.items.map((groupItem) => groupItem.href).join()}
                                    title={navItem.title}
                                />
                            );
                        }

                        if (navItem.href) {
                            return (
                                <LeftSidebarNavItem
                                    badge={navItem.badge}
                                    item={{
                                        current: navItem.href === currentNavItem?.href,
                                        name: navItem.title,
                                    }}
                                    key={navItem.href}
                                    toLink={navItem.href}
                                />
                            );
                        }

                        return (
                            <h3
                                className="px-2 pt-4 pb-1 text-sm font-semibold text-muted-foreground first:pt-0"
                                key={navItem.title}
                            >
                                {navItem.title}
                            </h3>
                        );
                    })}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title={title} />}
        >
            <div className="size-full">
                <Outlet />
            </div>
        </LayoutContainer>
    );
};

export default Settings;
