import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {
    getOnlyEnabledPlatformType,
    isPlatformTypeEnabled,
    resolvePlatformMode,
    resolveShellPlatformMode,
    selectOnlyEnabledPlatformType,
} from '@/shared/navigation/platformMode';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {beforeEach, describe, expect, it} from 'vitest';

describe('enabled platform types', () => {
    beforeEach(() => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: true}});
    });

    it('has no only type when both are enabled', () => {
        expect(getOnlyEnabledPlatformType()).toBeUndefined();
        expect(isPlatformTypeEnabled(PlatformType.AUTOMATION)).toBe(true);
        expect(isPlatformTypeEnabled(PlatformType.EMBEDDED)).toBe(true);
    });

    it('is Embedded when Automation is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: false, embeddedEnabled: true}});

        expect(getOnlyEnabledPlatformType()).toBe(PlatformType.EMBEDDED);
        expect(isPlatformTypeEnabled(PlatformType.AUTOMATION)).toBe(false);
    });

    it('is Automation when Embedded is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: false}});

        expect(getOnlyEnabledPlatformType()).toBe(PlatformType.AUTOMATION);
        expect(isPlatformTypeEnabled(PlatformType.EMBEDDED)).toBe(false);
    });
});

describe('selectOnlyEnabledPlatformType', () => {
    beforeEach(() => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: true}});
        usePlatformTypeStore.setState({currentType: undefined});
    });

    it('replaces the stored Embedded type when Embedded is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: true, embeddedEnabled: false}});
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        selectOnlyEnabledPlatformType();

        expect(usePlatformTypeStore.getState().currentType).toBe(PlatformType.AUTOMATION);
    });

    it('selects Embedded when nothing is stored and Automation is disabled', () => {
        applicationInfoStore.setState({platformType: {automationEnabled: false, embeddedEnabled: true}});

        selectOnlyEnabledPlatformType();

        expect(usePlatformTypeStore.getState().currentType).toBe(PlatformType.EMBEDDED);
    });

    it('leaves the choice open when both are enabled', () => {
        selectOnlyEnabledPlatformType();

        expect(usePlatformTypeStore.getState().currentType).toBeUndefined();
    });
});

describe('resolvePlatformMode', () => {
    it('takes Automation from the URL over the stored mode', () => {
        expect(resolvePlatformMode('/automation/projects', PlatformType.EMBEDDED)).toBe(PlatformType.AUTOMATION);
    });

    it('takes Embedded from the URL over the stored mode', () => {
        expect(resolvePlatformMode('/embedded/connections', PlatformType.AUTOMATION)).toBe(PlatformType.EMBEDDED);
    });

    it('uses the stored mode on a URL without a mode', () => {
        expect(resolvePlatformMode('/settings/users', PlatformType.EMBEDDED)).toBe(PlatformType.EMBEDDED);
    });

    it('falls back to Automation when the URL has no mode and none is stored', () => {
        expect(resolvePlatformMode('/settings/users', undefined)).toBe(PlatformType.AUTOMATION);
    });
});

describe('resolveShellPlatformMode', () => {
    it('uses the stored mode on an Organization settings page', () => {
        expect(resolveShellPlatformMode('/settings/users', PlatformType.EMBEDDED)).toBe(PlatformType.EMBEDDED);
    });

    it('takes the mode from an Automation or Embedded URL', () => {
        expect(resolveShellPlatformMode('/automation/projects', PlatformType.EMBEDDED)).toBe(PlatformType.AUTOMATION);
        expect(resolveShellPlatformMode('/embedded/connections', PlatformType.AUTOMATION)).toBe(PlatformType.EMBEDDED);
    });

    it('has no mode on a page outside Automation, Embedded and Organization settings', () => {
        expect(resolveShellPlatformMode('/platform/connectors', PlatformType.AUTOMATION)).toBeUndefined();
        expect(resolveShellPlatformMode('/settings-archive', PlatformType.AUTOMATION)).toBeUndefined();
    });
});
