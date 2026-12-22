import {DEVELOPMENT_ENVIRONMENT, PRODUCTION_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID} from '@/shared/hooks/useHasEmbeddedScope';
import {useViewableEmbeddedPageHrefs} from '@/shared/hooks/useViewableEmbeddedPageHrefs';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {permissionStore} from '@/shared/stores/usePermissionStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

describe('useViewableEmbeddedPageHrefs', () => {
    beforeEach(() => {
        applicationInfoStore.setState({application: {edition: EditionType.EE}});
        authenticationStore.setState({
            account: {authorities: ['ROLE_USER'], login: 'tester'} as never,
            authenticated: true,
        });
        environmentStore.setState({currentEnvironmentId: PRODUCTION_ENVIRONMENT});
        permissionStore.setState({embeddedScopeStates: {}});
    });

    it('hides Automations and Integrations outside Development even when WORKFLOW_VIEW is held in Development', () => {
        permissionStore.setState({
            embeddedScopeStates: {
                [DEVELOPMENT_ENVIRONMENT]: {scopes: ['WORKFLOW_VIEW'], status: 'loaded'},
                [PRODUCTION_ENVIRONMENT]: {scopes: ['CONNECTION_VIEW'], status: 'loaded'},
                [UNION_ENVIRONMENT_ID]: {scopes: ['CONNECTION_VIEW', 'WORKFLOW_VIEW'], status: 'loaded'},
            },
        } as never);

        const {result} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(result.current).not.toContain('/embedded/automations');
        expect(result.current).not.toContain('/embedded/integrations');
        expect(result.current).toContain('/embedded/connections');
    });

    it('hides Automations and Integrations in Development when WORKFLOW_VIEW is held only in Production', () => {
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        permissionStore.setState({
            embeddedScopeStates: {
                [DEVELOPMENT_ENVIRONMENT]: {scopes: ['CONNECTION_VIEW'], status: 'loaded'},
                [PRODUCTION_ENVIRONMENT]: {scopes: ['WORKFLOW_VIEW'], status: 'loaded'},
                [UNION_ENVIRONMENT_ID]: {scopes: ['CONNECTION_VIEW', 'WORKFLOW_VIEW'], status: 'loaded'},
            },
        } as never);

        const {result} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(result.current).not.toContain('/embedded/automations');
        expect(result.current).not.toContain('/embedded/integrations');
        expect(result.current).toContain('/embedded/connections');
    });

    it('shows Automation Configurations by the configuration view scope outside Development', () => {
        const {result: unscopedResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(unscopedResult.current).not.toContain('/embedded/automation-configurations');

        permissionStore.setState({
            embeddedScopeStates: {
                [DEVELOPMENT_ENVIRONMENT]: {scopes: ['INTEGRATION_INSTANCE_CONFIGURATION_VIEW'], status: 'loaded'},
                [PRODUCTION_ENVIRONMENT]: {scopes: ['INTEGRATION_INSTANCE_CONFIGURATION_VIEW'], status: 'loaded'},
            },
        } as never);

        const {result: scopedResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(scopedResult.current).toContain('/embedded/automation-configurations');

        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});

        const {result: developmentResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(developmentResult.current).not.toContain('/embedded/automation-configurations');
    });

    it('shows Integrations in Development when WORKFLOW_VIEW is held there', () => {
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        permissionStore.setState({
            embeddedScopeStates: {
                [DEVELOPMENT_ENVIRONMENT]: {scopes: ['WORKFLOW_VIEW'], status: 'loaded'},
                [UNION_ENVIRONMENT_ID]: {scopes: ['WORKFLOW_VIEW'], status: 'loaded'},
            },
        } as never);

        const {result} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(result.current).toEqual(['/embedded/integrations', '/embedded/automations']);
    });

    it('shows Trigger Subscriptions only to a tenant admin', () => {
        const {result: memberResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(memberResult.current).not.toContain('/embedded/trigger-subscriptions');

        authenticationStore.setState({
            account: {authorities: ['ROLE_ADMIN'], login: 'admin'} as never,
            authenticated: true,
        });

        const {result: tenantAdminResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(tenantAdminResult.current).toContain('/embedded/trigger-subscriptions');
    });

    it('hides Configurations in Development and shows them elsewhere', () => {
        permissionStore.setState({
            embeddedScopeStates: {
                [DEVELOPMENT_ENVIRONMENT]: {scopes: ['INTEGRATION_INSTANCE_CONFIGURATION_VIEW'], status: 'loaded'},
                [PRODUCTION_ENVIRONMENT]: {scopes: ['INTEGRATION_INSTANCE_CONFIGURATION_VIEW'], status: 'loaded'},
            },
        } as never);

        const {result: productionResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(productionResult.current).toContain('/embedded/configurations');

        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});

        const {result: developmentResult} = renderHook(() => useViewableEmbeddedPageHrefs());

        expect(developmentResult.current).not.toContain('/embedded/configurations');
    });
});
