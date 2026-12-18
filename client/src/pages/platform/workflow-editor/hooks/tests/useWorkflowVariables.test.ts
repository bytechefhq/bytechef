import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {VariablesApiI, registerVariablesApi} from '@/shared/edition/variables/variablesApi';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkflowVariables from '../useWorkflowVariables';

const variables = [{id: '1', name: 'API_URL', value: 'https://api'}];

const useWorkflowVariablesQueryMock = vi.fn<VariablesApiI['useWorkflowVariablesQuery']>();

describe('useWorkflowVariables', () => {
    beforeEach(() => {
        useWorkflowVariablesQueryMock.mockReset();
        useWorkflowVariablesQueryMock.mockReturnValue({data: variables});

        registerVariablesApi({useWorkflowVariablesQuery: useWorkflowVariablesQueryMock});

        environmentStore.setState({currentEnvironmentId: 2});
    });

    it('queries the current workspace variables in automation', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        const {result} = renderHook(() => useWorkflowVariables());

        expect(result.current).toEqual(variables);
        expect(useWorkflowVariablesQueryMock).toHaveBeenCalledWith({type: 'WORKSPACE', workspaceId: 7}, 2);
    });

    it('queries the embedded variables in embedded', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        renderHook(() => useWorkflowVariables());

        expect(useWorkflowVariablesQueryMock).toHaveBeenCalledWith({type: 'EMBEDDED'}, 2);
    });

    it('passes no scope when no workspace is selected', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
        useWorkspaceStore.setState({currentWorkspaceId: undefined});

        renderHook(() => useWorkflowVariables());

        expect(useWorkflowVariablesQueryMock).toHaveBeenCalledWith(undefined, 2);
    });
});
