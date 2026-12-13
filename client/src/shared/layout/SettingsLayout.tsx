import {usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {resolvePlatformMode} from '@/shared/navigation/platformMode';
import {toRedesignedSettingsPath} from '@/shared/navigation/settingsPaths';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {useMemo} from 'react';
import {useLocation} from 'react-router-dom';

import Settings, {SettingsNavItemI} from './Settings';
import {getSettingsNavItems} from './settingsNavItems';

const toRedesignedSettingsNavItem = (navItem: SettingsNavItemI): SettingsNavItemI => ({
    ...navItem,
    href: navItem.href ? toRedesignedSettingsPath(navItem.href) : navItem.href,
    items: navItem.items?.map(toRedesignedSettingsNavItem),
});

const SettingsLayout = () => {
    const currentType = usePlatformTypeStore((state) => state.currentType);

    const redesignedListsEnabled = useFeatureFlagsStore()('ff-7980');

    const {pathname} = useLocation();

    const platformMode = resolvePlatformMode(pathname, currentType);

    const sidebarNavItems = useMemo(() => {
        const navItems = getSettingsNavItems(platformMode);

        return redesignedListsEnabled ? navItems.map(toRedesignedSettingsNavItem) : navItems;
    }, [platformMode, redesignedListsEnabled]);

    return <Settings sidebarNavItems={sidebarNavItems} />;
};

export default SettingsLayout;
