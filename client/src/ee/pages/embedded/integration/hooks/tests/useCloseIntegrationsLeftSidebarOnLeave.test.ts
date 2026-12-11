import {useCloseIntegrationsLeftSidebarOnLeave} from '@/ee/pages/embedded/integration/hooks/useCloseIntegrationsLeftSidebarOnLeave';
import useIntegrationsLeftSidebarStore from '@/ee/pages/embedded/integration/stores/useIntegrationsLeftSidebarStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

describe('useCloseIntegrationsLeftSidebarOnLeave', () => {
    beforeEach(() => {
        useIntegrationsLeftSidebarStore.setState({leftSidebarOpen: true});
    });

    it('keeps the sidebar open while moving between integration workflows', () => {
        const {rerender} = renderHook(({pathname}) => useCloseIntegrationsLeftSidebarOnLeave(pathname), {
            initialProps: {pathname: '/embedded/integrations/1/integration-workflows/2'},
        });

        rerender({pathname: '/embedded/integrations/1/integration-workflows/3'});
        rerender({pathname: '/embedded/integrations/4/integration-workflows/5'});

        expect(useIntegrationsLeftSidebarStore.getState().leftSidebarOpen).toBe(true);
    });

    it('closes the sidebar when leaving the integration pages', () => {
        const {rerender} = renderHook(({pathname}) => useCloseIntegrationsLeftSidebarOnLeave(pathname), {
            initialProps: {pathname: '/embedded/integrations/1/integration-workflows/2'},
        });

        rerender({pathname: '/embedded/integrations'});

        expect(useIntegrationsLeftSidebarStore.getState().leftSidebarOpen).toBe(false);
    });
});
