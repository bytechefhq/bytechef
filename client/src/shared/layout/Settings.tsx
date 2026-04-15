import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import SettingsNavGroup, {SettingsNavGroupItemI} from '@/shared/layout/SettingsNavGroup';
import {toOriginalSettingsPath} from '@/shared/navigation/settingsPaths';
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

export const isNavItemCurrent = (pathname: string, href: string): boolean => {
    if (href.startsWith('/')) {
        return pathname === href || pathname.startsWith(`${href}/`);
    }

    return pathname.endsWith(`/${href}`) || pathname.includes(`/${href}/`);
};

const EMBEDDED_SETTINGS_PATH_PREFIX = '/embedded/settings/';

const SETTINGS_PATH_SEGMENT = '/settings/';

const getSettingsPageKey = (href: string | undefined) => {
    if (!href) {
        return href;
    }

    const originalHref = toOriginalSettingsPath(href);

    const segmentIndex = originalHref.lastIndexOf(SETTINGS_PATH_SEGMENT);

    return segmentIndex === -1 ? originalHref : originalHref.slice(segmentIndex + SETTINGS_PATH_SEGMENT.length);
};

const TENANT_ADMIN_NAV_ITEM_HREFS = new Set([
    'ai-providers',
    'ai/skills',
    'ai/web-search',
    'api-connectors',
    'audit-events',
    'billing',
    'components',
    'connections',
    'git-configuration',
    'global-custom-roles',
    'identity-providers',
    'notifications',
    'registered-clients',
    'trigger-events',
    'trusted-logins',
    'users',
    'workspaces',
]);

interface SettingsProps {
    sidebarNavItems: SettingsNavItemI[];
    title?: string;
}

export const useVisibleSettingsNavItems = (sidebarNavItems: SettingsNavItemI[]): SettingsNavItemI[] => {
    const billingEnabled = useApplicationInfoStore((state) => state.billing.enabled);
    const edition = useApplicationInfoStore((state) => state.application?.edition);
    const aiHubEnabled = useApplicationInfoStore((state) => state.ai.hub.enabled);
    const isFeatureFlagEnabled = useFeatureFlagsStore();
    const apiKeyViewGranted = useHasEmbeddedScope('API_KEY_VIEW');
    const embeddedMembersViewGranted = useHasEmbeddedScope('EMBEDDED_VIEW', UNION_ENVIRONMENT_ID);
    const embeddedSettingsManageGranted = useHasEmbeddedScope('EMBEDDED_SETTINGS_MANAGE');
    const tenantAdmin = useIsTenantAdmin();

    const embeddedPageGrants = new Map<string | undefined, boolean>([
        ['api-keys', apiKeyViewGranted],
        ['members', embeddedMembersViewGranted],
        ['signing-keys', embeddedSettingsManageGranted],
    ]);

    const isNavItemVisible = (navItem: SettingsNavItemI) => {
        const pageKey = getSettingsPageKey(navItem.href);

        if (navItem.href?.startsWith(EMBEDDED_SETTINGS_PATH_PREFIX) && edition !== EditionType.EE) {
            return false;
        }

        const embeddedPageGranted = navItem.href?.startsWith('/embedded/')
            ? embeddedPageGrants.get(pageKey)
            : undefined;

        if (embeddedPageGranted !== undefined) {
            return embeddedPageGranted;
        }

        if (!tenantAdmin && pageKey !== undefined && TENANT_ADMIN_NAV_ITEM_HREFS.has(pageKey)) {
            return false;
        }

        if (pageKey === 'identity-providers') {
            return isFeatureFlagEnabled('ff-1040');
        }

        if (pageKey === 'ai/hub') {
            return edition === EditionType.EE && aiHubEnabled;
        }

        if (pageKey === 'ai/rules' || navItem.href?.startsWith(EMBEDDED_SETTINGS_PATH_PREFIX)) {
            return edition === EditionType.EE && tenantAdmin;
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
            visibleNavItems
                .flatMap((navItem) => navItem.items ?? [navItem])
                .filter((navItem) => navItem.href && isNavItemCurrent(location.pathname, navItem.href))
                .sort((navItem, otherNavItem) => otherNavItem.href!.length - navItem.href!.length)[0],
        [location.pathname, visibleNavItems]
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
                                    badge={navItem.badge}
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
