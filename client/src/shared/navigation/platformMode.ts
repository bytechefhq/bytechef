import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {ORGANIZATION_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

const getUrlPlatformMode = (pathname: string): PlatformType | undefined => {
    if (pathname.startsWith('/automation/') || pathname === '/automation') {
        return PlatformType.AUTOMATION;
    }

    if (pathname.startsWith('/embedded/') || pathname === '/embedded') {
        return PlatformType.EMBEDDED;
    }

    return undefined;
};

export function isPlatformTypeEnabled(type: PlatformType): boolean {
    const {automationEnabled, embeddedEnabled} = applicationInfoStore.getState().platformType;

    return type === PlatformType.EMBEDDED ? embeddedEnabled : automationEnabled;
}

/**
 * The only part of the platform this server offers, or undefined when it offers both.
 */
export function getOnlyEnabledPlatformType(): PlatformType | undefined {
    const {automationEnabled, embeddedEnabled} = applicationInfoStore.getState().platformType;

    if (automationEnabled === embeddedEnabled) {
        return undefined;
    }

    return automationEnabled ? PlatformType.AUTOMATION : PlatformType.EMBEDDED;
}

export function resolvePlatformMode(pathname: string, storedType: PlatformType | undefined): PlatformType {
    return getUrlPlatformMode(pathname) ?? storedType ?? PlatformType.AUTOMATION;
}

export function resolveShellPlatformMode(
    pathname: string,
    storedType: PlatformType | undefined
): PlatformType | undefined {
    const isOrganizationSettingsPath =
        pathname === ORGANIZATION_SETTINGS_PATH || pathname.startsWith(`${ORGANIZATION_SETTINGS_PATH}/`);

    if (isOrganizationSettingsPath) {
        return resolvePlatformMode(pathname, storedType);
    }

    return getUrlPlatformMode(pathname);
}
