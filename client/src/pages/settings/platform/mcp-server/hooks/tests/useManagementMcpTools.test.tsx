import {ManagementMcpToolAreaId, ManagementMcpToolSectionId} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {createSections} from '../../components/tests/managementMcpToolGroupFixtures';
import useManagementMcpTools from '../useManagementMcpTools';

const hoisted = vi.hoisted(() => ({
    holdSectionsQuery: false,
    pendingMutations: [] as Array<{
        reject: (error: Error) => void;
        resolve: (value: unknown) => void;
        variables: Record<string, unknown>;
    }>,
    sections: [] as unknown[],
    sectionsError: null as Error | null,
    sectionsQueryCount: 0,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (document: {toString: () => string}, variables: Record<string, unknown>) => () => {
        if (String(document).includes('query managementMcpToolSections')) {
            hoisted.sectionsQueryCount++;

            if (hoisted.holdSectionsQuery) {
                return new Promise(() => undefined);
            }

            if (hoisted.sectionsError) {
                return Promise.reject(hoisted.sectionsError);
            }

            return Promise.resolve({managementMcpToolSections: hoisted.sections});
        }

        return new Promise((resolve, reject) => {
            hoisted.pendingMutations.push({reject, resolve, variables});
        });
    },
}));

const renderManagementMcpTools = () => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    );

    return renderHook(() => useManagementMcpTools(), {wrapper});
};

describe('useManagementMcpTools', () => {
    beforeEach(() => {
        hoisted.holdSectionsQuery = false;
        hoisted.pendingMutations.length = 0;
        hoisted.sections = [];
        hoisted.sectionsError = null;
        hoisted.sectionsQueryCount = 0;
    });

    it('reports a failed load', async () => {
        hoisted.sectionsError = new Error('failed');

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.error).toBe(hoisted.sectionsError);
            },
            {interval: 5, timeout: 5000}
        );

        expect(result.current.sections).toEqual([]);
    });

    it('loads the restored tools after a section is turned on', async () => {
        hoisted.sections = createSections({embeddedEnabled: false});

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setSectionEnabled(ManagementMcpToolSectionId.Embedded, true);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        hoisted.sections = createSections();

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolSectionEnabled: true});
        });

        await waitFor(
            () => {
                expect(result.current.sections[2].tools.map((tool) => tool.enabled)).toEqual([true, true]);
            },
            {interval: 5, timeout: 5000}
        );
    });

    it('restores the previous value when a tool change fails', async () => {
        hoisted.sections = createSections();

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setToolEnabled('getProject', false);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
                expect(result.current.sections[1].tools[0].enabled).toBe(false);
            },
            {interval: 5, timeout: 5000}
        );

        hoisted.holdSectionsQuery = true;

        await act(async () => {
            hoisted.pendingMutations[0].reject(new Error('failed'));
        });

        await waitFor(
            () => {
                expect(result.current.sections[1].tools[0].enabled).toBe(true);
            },
            {interval: 5, timeout: 5000}
        );
    });

    it('sends a second switch change only after the first one finished', async () => {
        const {result} = renderManagementMcpTools();

        act(() => {
            result.current.setToolEnabled('deleteProject', false);
            result.current.setToolEnabled('deleteWorkflow', false);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        expect(hoisted.pendingMutations[0].variables).toEqual({enabled: false, toolName: 'deleteProject'});

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolEnabled: true});
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(2);
            },
            {interval: 5, timeout: 5000}
        );

        expect(hoisted.pendingMutations[1].variables).toEqual({enabled: false, toolName: 'deleteWorkflow'});

        await act(async () => {
            hoisted.pendingMutations[1].resolve({updateManagementMcpToolEnabled: true});
        });
    });

    it('sends an area change only after a pending tool change finished', async () => {
        const {result} = renderManagementMcpTools();

        act(() => {
            result.current.setToolEnabled('deleteProject', false);
            result.current.setAreaEnabled(ManagementMcpToolAreaId.DataTables, false);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolEnabled: true});
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(2);
            },
            {interval: 5, timeout: 5000}
        );

        expect(hoisted.pendingMutations[1].variables).toEqual({area: 'DATA_TABLES', enabled: false});

        await act(async () => {
            hoisted.pendingMutations[1].resolve({updateManagementMcpToolAreaEnabled: true});
        });
    });

    it('turning an area off marks only its tools off', async () => {
        hoisted.sections = createSections();

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setAreaEnabled(ManagementMcpToolAreaId.DataTables, false);
        });

        await waitFor(
            () => {
                expect(result.current.sections[1].areas[1].enabled).toBe(false);
                expect(result.current.sections[1].areas[1].tools.map((tool) => tool.enabled)).toEqual([
                    false,
                    false,
                    false,
                ]);
                expect(result.current.sections[1].tools.map((tool) => tool.enabled)).toEqual([
                    true,
                    true,
                    false,
                    false,
                    false,
                ]);
            },
            {interval: 5, timeout: 5000}
        );

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolAreaEnabled: true});
        });
    });

    it('sends a section change only after a pending tool change finished', async () => {
        const {result} = renderManagementMcpTools();

        act(() => {
            result.current.setToolEnabled('deleteProject', false);
            result.current.setSectionEnabled(ManagementMcpToolSectionId.Embedded, false);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolEnabled: true});
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(2);
            },
            {interval: 5, timeout: 5000}
        );

        expect(hoisted.pendingMutations[1].variables).toEqual({enabled: false, section: 'EMBEDDED'});

        await act(async () => {
            hoisted.pendingMutations[1].resolve({updateManagementMcpToolSectionEnabled: true});
        });
    });

    it('turning a section off marks only its tools off', async () => {
        hoisted.sections = createSections();

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setSectionEnabled(ManagementMcpToolSectionId.Embedded, false);
        });

        await waitFor(
            () => {
                expect(result.current.sections[2].enabled).toBe(false);
                expect(result.current.sections[2].tools.map((tool) => tool.enabled)).toEqual([false, false]);
                expect(result.current.sections[0].tools.map((tool) => tool.enabled)).toEqual([true]);
            },
            {interval: 5, timeout: 5000}
        );

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
            },
            {interval: 5, timeout: 5000}
        );

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolSectionEnabled: true});
        });
    });

    it.each(['finishes', 'fails'])('keeps a queued switch change on screen when an earlier one %s', async (outcome) => {
        hoisted.sections = createSections();

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setToolEnabled('getProject', false);
            result.current.setToolEnabled('createProject', false);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
                expect(result.current.sections[1].tools[1].enabled).toBe(false);
            },
            {interval: 5, timeout: 5000}
        );

        await act(async () => {
            if (outcome === 'finishes') {
                hoisted.pendingMutations[0].resolve({updateManagementMcpToolEnabled: true});
            } else {
                hoisted.pendingMutations[0].reject(new Error('failed'));
            }
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(2);
            },
            {interval: 5, timeout: 5000}
        );

        expect(result.current.sections[1].tools[1].enabled).toBe(false);
        expect(hoisted.sectionsQueryCount).toBe(1);

        await act(async () => {
            hoisted.pendingMutations[1].resolve({updateManagementMcpToolEnabled: true});
        });

        await waitFor(
            () => {
                expect(hoisted.sectionsQueryCount).toBe(2);
                expect(result.current.sections[1].tools[0].enabled).toBe(true);
            },
            {interval: 5, timeout: 5000}
        );
    });

    it('marks a section and its areas as refreshing until their tools are loaded again', async () => {
        hoisted.sections = createSections().map((section) => ({
            ...section,
            areas: section.areas.map((area) => ({
                ...area,
                tools: area.tools.map((tool) => ({...tool, enabled: false})),
            })),
            enabled: section.id !== ManagementMcpToolSectionId.Automation,
        }));

        const {result} = renderManagementMcpTools();

        await waitFor(
            () => {
                expect(result.current.sections).toHaveLength(3);
            },
            {interval: 5, timeout: 5000}
        );

        act(() => {
            result.current.setSectionEnabled(ManagementMcpToolSectionId.Automation, true);
        });

        await waitFor(
            () => {
                expect(hoisted.pendingMutations).toHaveLength(1);
                expect(result.current.sections[1]).toMatchObject({enabled: true, refreshing: true});
                expect(result.current.sections[1].areas[0]).toMatchObject({refreshing: true});
            },
            {interval: 5, timeout: 5000}
        );

        hoisted.sections = createSections();

        await act(async () => {
            hoisted.pendingMutations[0].resolve({updateManagementMcpToolSectionEnabled: true});
        });

        await waitFor(
            () => {
                expect(result.current.sections[1]).not.toHaveProperty('refreshing');
                expect(result.current.sections[1].areas[0]).not.toHaveProperty('refreshing');
            },
            {interval: 5, timeout: 5000}
        );
    });
});
