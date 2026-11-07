import useClusterElementsViewModeStore from '@/pages/platform/workflow-editor/stores/useClusterElementsViewModeStore';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, renderHook, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useClusterElementNodes from '../useClusterElementNodes';

const {AI_AGENT_DEFINITION, getComponentDefinitionCallsMock} = vi.hoisted(() => {
    const AI_AGENT_DEFINITION: ComponentDefinition = {
        clusterElement: false,
        clusterElementTypes: [
            {label: 'Model', multipleElements: false, name: 'MODEL'},
            {label: 'Tools', multipleElements: true, name: 'TOOLS'},
        ],
        clusterRoot: true,
        connectionRequired: false,
        name: 'aiAgent',
        version: 1,
    };

    return {AI_AGENT_DEFINITION, getComponentDefinitionCallsMock: vi.fn()};
});

vi.mock('@/shared/middleware/platform/configuration', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/platform/configuration')>()),
    ComponentDefinitionApi: class {
        getComponentDefinition({componentName}: {componentName: string}) {
            getComponentDefinitionCallsMock(componentName);

            if (componentName === 'openai' || componentName === 'anthropic') {
                return Promise.resolve({clusterElementTypes: [], name: componentName, version: 1});
            }

            if (componentName === 'aiAgent') {
                return Promise.resolve(AI_AGENT_DEFINITION);
            }

            return Promise.reject(new Error(`Unexpected component: ${componentName}`));
        }
    },
}));

const WORKFLOW_DEFINITION = JSON.stringify({
    tasks: [
        {
            clusterElements: {
                model: {label: 'GPT', name: 'model_1', type: 'openai/v1/model'},
            },
            label: 'AI Agent',
            name: 'aiAgent_1',
            type: 'aiAgent/v1/chat',
        },
    ],
});

const WORKFLOW_DEFINITION_TWO_ROOTS = JSON.stringify({
    tasks: [
        {
            clusterElements: {model: {label: 'GPT', name: 'model_1', type: 'openai/v1/model'}},
            label: 'AI Agent 1',
            name: 'aiAgent_1',
            type: 'aiAgent/v1/chat',
        },
        {
            clusterElements: {model: {label: 'Claude', name: 'model_2', type: 'anthropic/v1/model'}},
            label: 'AI Agent 2',
            name: 'aiAgent_2',
            type: 'aiAgent/v1/chat',
        },
    ],
});

const WORKFLOW_DEFINITION_WITH_BROKEN_ROOT = JSON.stringify({
    tasks: [
        {
            clusterElements: {model: {label: 'GPT', name: 'model_1', type: 'openai/v1/model'}},
            label: 'AI Agent 1',
            name: 'aiAgent_1',
            type: 'aiAgent/v1/chat',
        },
        {
            clusterElements: {model: {label: 'GPT', name: 'model_2', type: 'openai/v1/model'}},
            label: 'Broken Agent',
            name: 'brokenAgent_1',
            type: 'brokenAgent/v1/chat',
        },
    ],
});

const WORKFLOW_DEFINITION_WITH_BROKEN_NESTED_MODEL = JSON.stringify({
    tasks: [
        {
            clusterElements: {model: {label: 'GPT', name: 'model_1', type: 'openai/v1/model'}},
            label: 'AI Agent 1',
            name: 'aiAgent_1',
            type: 'aiAgent/v1/chat',
        },
        {
            clusterElements: {model: {label: 'Broken', name: 'model_2', type: 'brokenModel/v1/model'}},
            label: 'AI Agent 2',
            name: 'aiAgent_2',
            type: 'aiAgent/v1/chat',
        },
    ],
});

const CLUSTER_ROOT_IDS = ['aiAgent_1'];
const TWO_CLUSTER_ROOT_IDS = ['aiAgent_1', 'aiAgent_2'];
const HEALTHY_AND_BROKEN_ROOT_IDS = ['aiAgent_1', 'brokenAgent_1'];
const EMPTY_ROOT_IDS: string[] = [];

describe('useClusterElementNodes', () => {
    let queryClient: QueryClient;

    function wrapper({children}: {children: ReactNode}) {
        return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
    }

    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        getComponentDefinitionCallsMock.mockClear();

        useWorkflowDataStore.setState({
            workflow: {definition: WORKFLOW_DEFINITION, id: 'workflow_1'},
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {aiAgent_1: AI_AGENT_DEFINITION},
            nestedClusterRootsComponentDefinitions: {},
            rootClusterElementNodeData: undefined,
        });
        useClusterElementsViewModeStore.setState({clusterElementsViewMode: 'dialog'});
    });

    it('builds one node per declared element type, all parented to the root', async () => {
        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        const nodeIds = result.current.nodesByRootId.aiAgent_1.map((node) => node.id);

        expect(nodeIds).toContain('model_1');
        expect(result.current.nodesByRootId.aiAgent_1.every((node) => node.parentId === 'aiAgent_1')).toBe(true);
        expect(result.current.nodesByRootId.aiAgent_1.some((node) => node.type === 'placeholder')).toBe(true);
    });

    it("adds the root's own card when in dialog view mode for it", async () => {
        useClusterElementsViewModeStore.setState({clusterElementsViewMode: 'dialog'});
        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: {
                componentName: 'aiAgent',
                name: 'aiAgent_1',
                type: 'aiAgent/v1/chat',
                workflowNodeName: 'aiAgent_1',
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
            } as any,
        });

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('aiAgent_1');
    });

    it("does not add the root's own card when rootClusterElementNodeData is seeded but view mode is box", async () => {
        useClusterElementsViewModeStore.setState({clusterElementsViewMode: 'box'});
        useWorkflowEditorStore.setState({
            rootClusterElementNodeData: {
                componentName: 'aiAgent',
                name: 'aiAgent_1',
                type: 'aiAgent/v1/chat',
                workflowNodeName: 'aiAgent_1',
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
            } as any,
        });

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).not.toContain('aiAgent_1');
    });

    it('builds member nodes from the given read-only definition instead of the editor workflow', async () => {
        useWorkflowDataStore.setState({
            workflow: {definition: '{}', id: 'workflow_1'},
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS, WORKFLOW_DEFINITION), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('model_1');
    });

    it("refetches a root's definition the editor cached for another version of the component", async () => {
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {aiAgent_1: {...AI_AGENT_DEFINITION, version: 2}},
        });

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS, WORKFLOW_DEFINITION), {wrapper});

        await waitFor(() => {
            expect(useWorkflowEditorStore.getState().clusterRootComponentDefinitions.aiAgent_1.version).toBe(1);
        });

        expect(getComponentDefinitionCallsMock).toHaveBeenCalledWith('aiAgent');

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });
    });

    it('returns no nodes at all for a root whose own definition has not resolved yet', () => {
        useWorkflowEditorStore.setState({clusterRootComponentDefinitions: {}});

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        expect(result.current.nodesByRootId.aiAgent_1).toEqual([]);
    });

    it("fetches a root's own component definition itself when nothing has pre-seeded it, the main-canvas box path", async () => {
        useWorkflowEditorStore.setState({clusterRootComponentDefinitions: {}});

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(useWorkflowEditorStore.getState().clusterRootComponentDefinitions.aiAgent_1).toEqual(
            AI_AGENT_DEFINITION
        );
        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('model_1');
    });

    it('is not ready when the shared nested-definitions map holds only an unrelated component', () => {
        useWorkflowEditorStore.setState({
            nestedClusterRootsComponentDefinitions: {
                unrelatedComponent: {
                    actionClusterElementTypes: {},
                    clusterElementClusterElementTypes: {},
                    clusterElementTypes: [],
                },
            },
        });

        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        expect(result.current.definitionsReady).toBe(false);
    });

    it('resolves nested definitions independently across multiple roots', async () => {
        useWorkflowDataStore.setState({
            workflow: {definition: WORKFLOW_DEFINITION_TWO_ROOTS, id: 'workflow_1'},
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {aiAgent_1: AI_AGENT_DEFINITION, aiAgent_2: AI_AGENT_DEFINITION},
            nestedClusterRootsComponentDefinitions: {},
        });

        const {result} = renderHook(() => useClusterElementNodes(TWO_CLUSTER_ROOT_IDS), {wrapper});

        expect(result.current.definitionsReady).toBe(false);

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('model_1');
        expect(result.current.nodesByRootId.aiAgent_2.map((node) => node.id)).toContain('model_2');
    });

    it('returns the same nodesByRootId/edgesByRootId references across renders when no roots are requested', () => {
        const {rerender, result} = renderHook(() => useClusterElementNodes(EMPTY_ROOT_IDS), {wrapper});

        const firstNodesByRootId = result.current.nodesByRootId;
        const firstEdgesByRootId = result.current.edgesByRootId;

        act(() => {
            useWorkflowDataStore.setState({
                workflow: {definition: WORKFLOW_DEFINITION_TWO_ROOTS, id: 'workflow_1'},
            } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        });

        rerender();

        expect(result.current.nodesByRootId).toBe(firstNodesByRootId);
        expect(result.current.edgesByRootId).toBe(firstEdgesByRootId);
    });

    it("fails open when one root's own definition fetch rejects: that root stays unboxed and everything else still settles", async () => {
        useWorkflowDataStore.setState({
            workflow: {definition: WORKFLOW_DEFINITION_WITH_BROKEN_ROOT, id: 'workflow_1'},
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {},
            nestedClusterRootsComponentDefinitions: {},
        });

        const {result} = renderHook(() => useClusterElementNodes(HEALTHY_AND_BROKEN_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(useWorkflowEditorStore.getState().clusterRootComponentDefinitions.aiAgent_1).toEqual(
            AI_AGENT_DEFINITION
        );
        expect(useWorkflowEditorStore.getState().clusterRootComponentDefinitions.brokenAgent_1).toBeUndefined();
        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('model_1');
        expect(result.current.nodesByRootId.brokenAgent_1).toEqual([]);
    });

    it("fails open when one nested element's definition fetch rejects: definitionsReady still settles and both roots still build", async () => {
        useWorkflowDataStore.setState({
            workflow: {definition: WORKFLOW_DEFINITION_WITH_BROKEN_NESTED_MODEL, id: 'workflow_1'},
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {aiAgent_1: AI_AGENT_DEFINITION, aiAgent_2: AI_AGENT_DEFINITION},
            nestedClusterRootsComponentDefinitions: {},
        });

        const {result} = renderHook(() => useClusterElementNodes(TWO_CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        expect(useWorkflowEditorStore.getState().nestedClusterRootsComponentDefinitions.openai).toBeDefined();
        expect(result.current.nodesByRootId.aiAgent_1.map((node) => node.id)).toContain('model_1');

        expect(useWorkflowEditorStore.getState().nestedClusterRootsComponentDefinitions.brokenModel).toBeUndefined();
        expect(result.current.nodesByRootId.aiAgent_2.map((node) => node.id)).toContain('model_2');
    });

    it('neither refetches definitions nor rebuilds nodes when only a parameter changes', async () => {
        const {result} = renderHook(() => useClusterElementNodes(CLUSTER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        const nodesByRootIdBeforeSave = result.current.nodesByRootId;
        const definitionFetchCountBeforeSave = getComponentDefinitionCallsMock.mock.calls.length;

        await act(async () => {
            useWorkflowDataStore.setState({
                workflow: {
                    definition: JSON.stringify({
                        tasks: [
                            {
                                clusterElements: {
                                    model: {
                                        label: 'GPT',
                                        name: 'model_1',
                                        parameters: {temperature: 1},
                                        type: 'openai/v1/model',
                                    },
                                },
                                label: 'AI Agent',
                                name: 'aiAgent_1',
                                type: 'aiAgent/v1/chat',
                            },
                        ],
                    }),
                    id: 'workflow_1',
                },
            } as Parameters<typeof useWorkflowDataStore.setState>[0]);

            await new Promise((resolve) => setTimeout(resolve, 10));
        });

        expect(getComponentDefinitionCallsMock.mock.calls.length).toBe(definitionFetchCountBeforeSave);
        expect(result.current.nodesByRootId).toBe(nodesByRootIdBeforeSave);
    });

    it("filters each box-mode root's placeholders by its own operation, not the selected root's", async () => {
        const vectorStoreDefinition: ComponentDefinition = {
            actionClusterElementTypes: {search: ['EMBEDDING']},
            clusterElement: false,
            clusterElementTypes: [
                {label: 'Document Reader', multipleElements: false, name: 'DOCUMENT_READER'},
                {label: 'Embedding', multipleElements: false, name: 'EMBEDDING'},
                {label: 'Loader', multipleElements: false, name: 'LOADER'},
            ],
            clusterRoot: true,
            connectionRequired: false,
            name: 'pinecone',
            version: 1,
        };

        useClusterElementsViewModeStore.setState({clusterElementsViewMode: 'box'});
        useWorkflowDataStore.setState({
            workflow: {
                definition: JSON.stringify({
                    tasks: [{clusterElements: {}, label: 'Pinecone', name: 'pinecone_1', type: 'pinecone/v1/search'}],
                }),
                id: 'workflow_1',
            },
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {pinecone_1: vectorStoreDefinition},
            rootClusterElementNodeData: undefined,
        });

        const {result} = renderHook(() => useClusterElementNodes(['pinecone_1']), {wrapper});

        await waitFor(() => {
            expect(result.current.definitionsReady).toBe(true);
        });

        const placeholderTypes = result.current.nodesByRootId.pinecone_1
            .filter((node) => node.type === 'placeholder')
            .map((node) => node.data.clusterElementType);

        expect(placeholderTypes).toEqual(['embedding']);
        expect(result.current.edgesByRootId.pinecone_1.map((edge) => edge.sourceHandle)).toEqual(['embedding-handle']);
    });
});

describe('useClusterElementNodes with a trigger cluster root', () => {
    const BROWSER_DEFINITION: ComponentDefinition = {
        clusterElement: false,
        clusterElementTypes: [
            {label: 'Voice Agent', multipleElements: false, name: 'VOICE_AGENT'},
            {label: 'Tools', multipleElements: true, name: 'TOOLS'},
        ],
        clusterRoot: true,
        connectionRequired: false,
        name: 'browser',
        version: 1,
    };

    const TRIGGER_ROOT_IDS = ['trigger_1'];

    let queryClient: QueryClient;

    function wrapper({children}: {children: ReactNode}) {
        return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
    }

    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        useWorkflowDataStore.setState({
            workflow: {
                definition: JSON.stringify({
                    tasks: [],
                    triggers: [
                        {
                            clusterElements: {
                                tools: [],
                                voiceAgent: {label: 'Deepgram', name: 'voiceAgent_1', type: 'deepgram/v1/voiceAgent'},
                            },
                            label: 'Browser Voice Session',
                            name: 'trigger_1',
                            type: 'browser/v1/voiceSession',
                        },
                    ],
                }),
                id: 'workflow_1',
            },
        } as Parameters<typeof useWorkflowDataStore.setState>[0]);
        useWorkflowEditorStore.setState({
            clusterRootComponentDefinitions: {trigger_1: BROWSER_DEFINITION},
            nestedClusterRootsComponentDefinitions: {
                deepgram: {
                    actionClusterElementTypes: {},
                    clusterElementClusterElementTypes: {},
                    clusterElementTypes: [],
                },
            },
            rootClusterElementNodeData: undefined,
        });
        useClusterElementsViewModeStore.setState({clusterElementsViewMode: 'box'});
    });

    it('builds the voice agent element of a trigger root, parented to that trigger', async () => {
        const {result} = renderHook(() => useClusterElementNodes(TRIGGER_ROOT_IDS), {wrapper});

        await waitFor(() => {
            expect(result.current.nodesByRootId.trigger_1.map((node) => node.id)).toContain('voiceAgent_1');
        });

        expect(result.current.nodesByRootId.trigger_1.every((node) => node.parentId === 'trigger_1')).toBe(true);
    });
});
