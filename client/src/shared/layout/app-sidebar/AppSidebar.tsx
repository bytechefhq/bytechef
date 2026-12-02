import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    Sidebar,
    SidebarContent,
    SidebarFooter,
    SidebarGroup,
    SidebarGroupContent,
    SidebarHeader,
    SidebarMenu,
    SidebarMenuButton,
    SidebarMenuItem,
    SidebarRail,
    useSidebar,
} from '@/components/ui/sidebar';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import EnvironmentSelect from '@/shared/components/EnvironmentSelect';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {ENVIRONMENT_CONFIGS} from '@/shared/constants/environmentConfigs';
import {useAccessibleEmbeddedEnvironmentIds} from '@/shared/hooks/useAccessibleEmbeddedEnvironmentIds';
import {useAccessibleEnvironmentIds} from '@/shared/hooks/useAccessibleEnvironmentIds';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {type LucideIcon, PanelLeftIcon} from 'lucide-react';
import {Fragment, useCallback, useEffect, useMemo, useState} from 'react';
import {Link, useLocation, useNavigate} from 'react-router-dom';

import AppSidebarCollapsedGroup from './AppSidebarCollapsedGroup';
import AppSidebarCollapsibleGroup from './AppSidebarCollapsibleGroup';
import {AppSidebarFooter} from './AppSidebarFooter';
import AppSidebarNewLayoutCard from './AppSidebarNewLayoutCard';
import {AppSidebarSearch} from './AppSidebarSearch';
import {AppSidebarWorkspaceSelect} from './AppSidebarWorkspaceSelect';

export interface AppSidebarNavGroupI {
    icon: LucideIcon;
    name: string;
}

export interface AppSidebarNavItemI {
    badge?: string;
    group?: AppSidebarNavGroupI;
    href: string;
    icon: LucideIcon;
    name: string;
}

interface AppSidebarNavSectionI {
    group?: AppSidebarNavGroupI;
    items: AppSidebarNavItemI[];
}

interface AppSidebarProps {
    navigation: AppSidebarNavItemI[];
}

export function AppSidebar({navigation}: AppSidebarProps) {
    const [manuallyOpenedGroup, setManuallyOpenedGroup] = useState<{name: string | null; pathname: string}>();
    const [openFlyoutName, setOpenFlyoutName] = useState<string | null>(null);

    const {pathname} = useLocation();

    const navigate = useNavigate();

    const {isMobile, state, toggleSidebar} = useSidebar();

    const currentEnvironmentId = useEnvironmentStore((environmentState) => environmentState.currentEnvironmentId);
    const setCurrentEnvironmentId = useEnvironmentStore((environmentState) => environmentState.setCurrentEnvironmentId);
    const currentType = usePlatformTypeStore((platformTypeState) => platformTypeState.currentType);
    const currentWorkspaceId = useWorkspaceStore((workspaceState) => workspaceState.currentWorkspaceId);

    const accessibleAutomationEnvironmentIds = useAccessibleEnvironmentIds(
        currentType === PlatformType.AUTOMATION ? currentWorkspaceId : undefined
    );
    const accessibleEmbeddedEnvironmentIds = useAccessibleEmbeddedEnvironmentIds(currentType === PlatformType.EMBEDDED);

    const accessibleEnvironmentIds =
        currentType === PlatformType.EMBEDDED ? accessibleEmbeddedEnvironmentIds : accessibleAutomationEnvironmentIds;

    const collapsed = state === 'collapsed' && !isMobile;

    const activeHref = useMemo(() => {
        const matches = navigation.filter((item) => pathname === item.href || pathname.startsWith(`${item.href}/`));

        return matches.reduce((longest, item) => (item.href.length > longest.length ? item.href : longest), '');
    }, [navigation, pathname]);

    const isActive = (href: string) => href === activeHref;

    const isOnPath = (href: string) => pathname === href || pathname.startsWith(`${href}/`);

    const getEnvironmentSwitchPath = (environmentId: number) => {
        if (environmentId === DEVELOPMENT_ENVIRONMENT) {
            return undefined;
        }

        if (isOnPath('/automation/projects2')) {
            return '/automation/project-deployments2';
        } else if (isOnPath('/automation/projects')) {
            return '/automation/deployments';
        } else if (isOnPath('/embedded/integrations2')) {
            return '/embedded/configurations2';
        } else if (isOnPath('/embedded/integrations')) {
            return '/embedded/configurations';
        } else if (isOnPath('/embedded/automations2') || isOnPath('/embedded/automations')) {
            return '/embedded/automation-configurations';
        }

        return undefined;
    };

    const sections = useMemo(() => {
        const foldedSections: AppSidebarNavSectionI[] = [];

        for (const item of navigation) {
            const lastSection = foldedSections[foldedSections.length - 1];

            if (lastSection && lastSection.group?.name === item.group?.name) {
                lastSection.items.push(item);
            } else {
                foldedSections.push({group: item.group, items: [item]});
            }
        }

        return foldedSections;
    }, [navigation]);

    const activeGroupName =
        sections.find((section) => section.group && section.items.some((item) => isActive(item.href)))?.group?.name ??
        null;

    const openGroupName = manuallyOpenedGroup?.pathname === pathname ? manuallyOpenedGroup.name : activeGroupName;

    const handleCollapsibleOpenChange = useCallback(
        (name: string, open: boolean) => setManuallyOpenedGroup({name: open ? name : null, pathname}),
        [pathname]
    );

    const handleFlyoutOpenChange = useCallback((name: string, open: boolean) => {
        setOpenFlyoutName((currentName) => {
            if (open) {
                return name;
            }

            return currentName === name ? null : currentName;
        });
    }, []);

    useEffect(() => {
        if (
            !accessibleEnvironmentIds ||
            accessibleEnvironmentIds.length === 0 ||
            accessibleEnvironmentIds.includes(currentEnvironmentId)
        ) {
            return;
        }

        const [firstAccessibleEnvironmentId] = accessibleEnvironmentIds;

        setCurrentEnvironmentId(firstAccessibleEnvironmentId);

        const environmentSwitchPath = getEnvironmentSwitchPath(firstAccessibleEnvironmentId);

        if (environmentSwitchPath) {
            void navigate(environmentSwitchPath);
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [accessibleEnvironmentIds, currentEnvironmentId, setCurrentEnvironmentId]);

    useEffect(() => {
        const {documentElement} = document;
        const sidebarTheme = ENVIRONMENT_CONFIGS[currentEnvironmentId]?.sidebarTheme;

        if (!sidebarTheme) {
            documentElement.removeAttribute('data-environment');

            return;
        }

        documentElement.setAttribute('data-environment', sidebarTheme);

        return () => documentElement.removeAttribute('data-environment');
    }, [currentEnvironmentId]);

    return (
        <Sidebar className="h-full border-sidebar-border" collapsible="icon">
            <SidebarHeader className="py-[13px] group-data-[collapsible=icon]:gap-3 group-data-[collapsible=icon]:pb-[10px]">
                <div className="flex items-center justify-between gap-2 group-data-[collapsible=icon]:flex-col group-data-[collapsible=icon]:gap-3">
                    <AppSidebarWorkspaceSelect />

                    {pathname !== '/' && (
                        <EnvironmentSelect
                            getSwitchPath={getEnvironmentSwitchPath}
                            variant="icon"
                            visibleEnvironmentIds={accessibleEnvironmentIds}
                        />
                    )}

                    {!collapsed && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Close sidebar"
                                    className="size-auto shrink-0 p-0 text-muted-foreground hover:bg-transparent hover:text-foreground [&_svg]:size-5"
                                    icon={<PanelLeftIcon />}
                                    onClick={toggleSidebar}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent side="right">Close sidebar</TooltipContent>
                        </Tooltip>
                    )}
                </div>

                <AppSidebarSearch />
            </SidebarHeader>

            <SidebarContent>
                <SidebarGroup>
                    <SidebarGroupContent>
                        <nav aria-label="Main navigation">
                            <SidebarMenu className="group-data-[collapsible=icon]:items-center">
                                {sections.map((section, sectionIndex) => {
                                    const group = section.items.length < 2 ? undefined : section.group;

                                    return (
                                        <Fragment key={`${section.group?.name || 'main'}-${sectionIndex}`}>
                                            {group && collapsed && (
                                                <AppSidebarCollapsedGroup
                                                    group={group}
                                                    isActive={isActive}
                                                    items={section.items}
                                                    onOpenChange={handleFlyoutOpenChange}
                                                    open={openFlyoutName === group.name}
                                                />
                                            )}

                                            {group && !collapsed && (
                                                <AppSidebarCollapsibleGroup
                                                    group={group}
                                                    isActive={isActive}
                                                    items={section.items}
                                                    onOpenChange={handleCollapsibleOpenChange}
                                                    open={openGroupName === group.name}
                                                />
                                            )}

                                            {!group &&
                                                section.items.map((item) => (
                                                    <SidebarMenuItem key={item.name}>
                                                        <SidebarMenuButton
                                                            asChild
                                                            className="h-10 gap-3 text-sm group-data-[collapsible=icon]:!size-9 group-data-[collapsible=icon]:justify-center group-data-[collapsible=icon]:gap-0 data-[active=true]:font-medium data-[active=true]:text-sidebar-active-foreground [&>svg]:size-5"
                                                            isActive={isActive(item.href)}
                                                            tooltip={item.name}
                                                        >
                                                            <Link className="relative" to={item.href}>
                                                                <item.icon aria-hidden="true" />

                                                                <span className="truncate">{item.name}</span>

                                                                {item.badge && (
                                                                    <Badge
                                                                        className="ml-auto px-1.5 py-0 text-[10px] leading-4 group-data-[collapsible=icon]:absolute group-data-[collapsible=icon]:top-0.5 group-data-[collapsible=icon]:right-0 group-data-[collapsible=icon]:ml-0 group-data-[collapsible=icon]:px-[3px] group-data-[collapsible=icon]:text-[7px] group-data-[collapsible=icon]:leading-[9px]"
                                                                        label={item.badge}
                                                                        styleType="primary-outline"
                                                                        weight="semibold"
                                                                    />
                                                                )}
                                                            </Link>
                                                        </SidebarMenuButton>
                                                    </SidebarMenuItem>
                                                ))}
                                        </Fragment>
                                    );
                                })}
                            </SidebarMenu>
                        </nav>
                    </SidebarGroupContent>
                </SidebarGroup>
            </SidebarContent>

            <SidebarFooter>
                <AppSidebarNewLayoutCard />

                <AppSidebarFooter />
            </SidebarFooter>

            <SidebarRail />
        </Sidebar>
    );
}
