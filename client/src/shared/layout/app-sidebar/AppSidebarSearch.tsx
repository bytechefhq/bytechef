import {SidebarMenuButton, useSidebar} from '@/components/ui/sidebar';
import {formatShortcut, isMacPlatform} from '@/shared/command-bar/shortcuts';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import BetaBadge from '@/shared/components/BetaBadge';
import {SearchIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

const BADGE_CLASS_NAME = 'px-1.5 py-0 text-[10px] leading-4';

const COLLAPSED_BADGE_CLASS_NAME = 'absolute right-0 top-0.5 px-[3px] py-0 text-[7px] leading-[9px]';

export function AppSidebarSearch() {
    const setOpen = useCommandBarStore((state) => state.setOpen);

    const {isMobile, setOpenMobile, state} = useSidebar();

    const collapsed = state === 'collapsed' && !isMobile;
    const isMac = isMacPlatform();
    const shortcut = formatShortcut({chords: ['mod+k']}, isMac);

    const handleClick = () => {
        if (isMobile) {
            setOpenMobile(false);
        }

        setOpen(true);
    };

    return (
        <SidebarMenuButton
            aria-haspopup="dialog"
            aria-keyshortcuts={isMac ? 'Meta+K' : 'Control+K'}
            aria-label="Search Beta"
            className={twMerge(
                'relative h-9 gap-2 text-sm text-muted-foreground',
                collapsed
                    ? 'mx-auto group-data-[collapsible=icon]:!size-9 group-data-[collapsible=icon]:justify-center group-data-[collapsible=icon]:gap-0 [&>svg]:size-5'
                    : 'w-full border border-sidebar-border px-2 [&>svg]:size-4'
            )}
            onClick={handleClick}
            tooltip={
                collapsed
                    ? {
                          children: (
                              <span className="flex items-center gap-2">
                                  <span>Search</span>

                                  <BetaBadge className={BADGE_CLASS_NAME} />

                                  <span className="opacity-70">{shortcut}</span>
                              </span>
                          ),
                      }
                    : undefined
            }
        >
            <SearchIcon aria-hidden="true" />

            {!collapsed && <span className="truncate">Search</span>}

            <BetaBadge className={collapsed ? COLLAPSED_BADGE_CLASS_NAME : BADGE_CLASS_NAME} />

            {!collapsed && (
                <span aria-hidden="true" className="ml-auto shrink-0 pl-2 text-xs whitespace-nowrap">
                    {shortcut}
                </span>
            )}
        </SidebarMenuButton>
    );
}
