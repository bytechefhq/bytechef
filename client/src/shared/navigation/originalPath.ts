import {REDESIGNED_LIST_HREFS} from '@/shared/navigation/automationNavigation';
import {REDESIGNED_EMBEDDED_LIST_HREFS} from '@/shared/navigation/embeddedNavigation';
import {REDESIGNED_SETTINGS_HREFS} from '@/shared/navigation/settingsPaths';

const ORIGINAL_HREFS = new Map(
    Object.entries({
        ...REDESIGNED_LIST_HREFS,
        ...REDESIGNED_EMBEDDED_LIST_HREFS,
        ...REDESIGNED_SETTINGS_HREFS,
    }).map(([originalHref, redesignedHref]) => [redesignedHref, originalHref])
);

export const toOriginalPath = (path: string): string => {
    for (const [redesignedHref, originalHref] of ORIGINAL_HREFS) {
        if (path === redesignedHref || path.startsWith(`${redesignedHref}/`)) {
            return `${originalHref}${path.slice(redesignedHref.length)}`;
        }
    }

    return path;
};
