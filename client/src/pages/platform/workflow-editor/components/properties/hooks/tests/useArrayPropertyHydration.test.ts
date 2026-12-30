import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => {
    const mockSaveProperty = vi.fn();

    type StoreShapeType = {
        currentNode: {
            componentName?: string;
            metadata?: {ui?: {dynamicPropertyTypes?: Record<string, string>}};
            parameters?: Record<string, unknown>;
            workflowNodeName?: string;
        } | null;
    };

    const storeState: StoreShapeType = {
        currentNode: null,
    };

    return {
        mockSaveProperty,
        storeState,
    };
});

vi.mock('../../../../utils/saveProperty', () => ({
    default: hoisted.mockSaveProperty,
}));

vi.mock('../../../../stores/useWorkflowNodeDetailsPanelStore', () => ({
    default: Object.assign((selector: (state: typeof hoisted.storeState) => unknown) => selector(hoisted.storeState), {
        getState: () => hoisted.storeState,
    }),
}));

vi.mock('../../../../stores/useWorkflowDataStore', () => ({
    default: (selector: (state: {workflow: {id: string}}) => unknown) => selector({workflow: {id: 'workflow-1'}}),
}));

vi.mock('../../../../providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({
        updateClusterElementParameterMutation: undefined,
        updateWorkflowNodeParameterMutation: {mutateAsync: vi.fn()},
    }),
}));

describe('useArrayProperty — hydration from currentNode.parameters', () => {
    beforeEach(() => {
        vi.clearAllMocks();
    });

    afterEach(() => {
        hoisted.storeState.currentNode = null;
    });

    it('hydrates items on REMOUNT with items:null (exact var_v1 shape)', async () => {
        hoisted.storeState.currentNode = {
            componentName: 'var',
            metadata: {
                ui: {
                    dynamicPropertyTypes: {
                        'value[0]': 'STRING',
                        'value[1]': 'STRING',
                        'value[2]': 'STRING',
                    },
                },
            },
            parameters: {
                type: 'ARRAY',
                value: ['www', 'wqewqe', 'rrrr'],
            },
            workflowNodeName: 'var_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        // First mount (user originally added 3 items).
        const first = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'value',
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                property: {controlType: 'ARRAY_BUILDER', items: null, name: 'value', type: 'ARRAY'} as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        expect(first.result.current.arrayItems).toHaveLength(3);

        // Simulate "switch to Description tab" — unmount Properties.
        first.unmount();

        // Simulate "switch back to Properties" — fresh mount.
        // currentNode in the store is unchanged from before (Zustand store persists).
        const second = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'value',
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                property: {controlType: 'ARRAY_BUILDER', items: null, name: 'value', type: 'ARRAY'} as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        expect(second.result.current.arrayItems).toHaveLength(3);
    });

    it('hydrates items when parameterValue contains a null slot (reproduces add-then-tab-switch)', async () => {
        // Server's setParameter may leave a null in the array when the user clicks
        // "Add" for a new item but hasn't typed a value yet. On tab return we hit
        // hydration with a null value. This checks the third branch handles it.
        hoisted.storeState.currentNode = {
            componentName: 'var',
            metadata: {
                ui: {
                    dynamicPropertyTypes: {
                        'value[0]': 'STRING',
                        'value[1]': 'STRING',
                    },
                },
            },
            parameters: {
                type: 'ARRAY',
                value: ['www', null],
            },
            workflowNodeName: 'var_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const {result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'value',
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                property: {controlType: 'ARRAY_BUILDER', items: null, name: 'value', type: 'ARRAY'} as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        expect(result.current.arrayItems).toHaveLength(2);
    });

    it('does not crash when a nested condition array contains a null hole (issue #5402)', async () => {
        hoisted.storeState.currentNode = {
            componentName: 'condition',
            parameters: {
                conditions: [[{operation: 'CONTAINS', type: 'string', value1: '${var_1}', value2: 'x'}, null]],
            },
            workflowNodeName: 'condition_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const conditionTypeItems = ['boolean', 'dateTime', 'number', 'string'].map((typeName) => ({
            name: typeName,
            properties: [
                {controlType: 'TEXT', name: 'value1', type: 'STRING'},
                {controlType: 'SELECT', name: 'operation', type: 'STRING'},
                {controlType: 'TEXT', name: 'value2', type: 'STRING'},
            ],
            type: 'OBJECT',
        }));

        const {result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'conditions[0]',
                property: {
                    controlType: 'ARRAY_BUILDER',
                    items: conditionTypeItems,
                    name: '0',
                    type: 'ARRAY',
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        const items = result.current.arrayItems as Array<{name: string}>;

        expect(items).toHaveLength(1);
        expect(items[0].name).toBe('0');
    });

    it('keeps original index-based names for items surviving a leading null hole (issue #5402)', async () => {
        // The surviving item's name must stay aligned with its index in the saved
        // array, otherwise its parameter path would point at the null slot.
        hoisted.storeState.currentNode = {
            componentName: 'condition',
            parameters: {
                conditions: [[null, {operation: 'CONTAINS', type: 'string', value1: '${var_1}', value2: 'x'}]],
            },
            workflowNodeName: 'condition_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const conditionTypeItems = ['boolean', 'dateTime', 'number', 'string'].map((typeName) => ({
            name: typeName,
            properties: [
                {controlType: 'TEXT', name: 'value1', type: 'STRING'},
                {controlType: 'SELECT', name: 'operation', type: 'STRING'},
                {controlType: 'TEXT', name: 'value2', type: 'STRING'},
            ],
            type: 'OBJECT',
        }));

        const {result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'conditions[0]',
                property: {
                    controlType: 'ARRAY_BUILDER',
                    items: conditionTypeItems,
                    name: '0',
                    type: 'ARRAY',
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        const items = result.current.arrayItems as Array<{name: string}>;

        expect(items).toHaveLength(1);
        expect(items[0].name).toBe('1');
    });

    it('hydrates three STRING items from parameters.value on mount (var component scenario)', async () => {
        // This mirrors the workflow JSON from the bug report:
        //   parameters: {type: 'ARRAY', value: ['www', 'wqewqe', 'rrrr']}
        //   metadata.ui.dynamicPropertyTypes: {value[0]: 'STRING', value[1]: 'STRING', value[2]: 'STRING'}
        hoisted.storeState.currentNode = {
            componentName: 'var',
            metadata: {
                ui: {
                    dynamicPropertyTypes: {
                        'value[0]': 'STRING',
                        'value[1]': 'STRING',
                        'value[2]': 'STRING',
                    },
                },
            },
            parameters: {
                type: 'ARRAY',
                value: ['www', 'wqewqe', 'rrrr'],
            },
            workflowNodeName: 'var_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const {result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'value',
                property: {
                    controlType: 'ARRAY_BUILDER',
                    name: 'value',
                    type: 'ARRAY',
                    // Var component's array(VALUE) has no items() specified.
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any,
            })
        );

        // Allow the mount-time hydration effect to run.
        await act(async () => {
            await Promise.resolve();
        });

        expect(result.current.arrayItems).toHaveLength(3);

        const items = result.current.arrayItems as Array<{defaultValue: unknown; type: string}>;

        expect(items[0].defaultValue).toBe('www');
        expect(items[0].type).toBe('STRING');
        expect(items[1].defaultValue).toBe('wqewqe');
        expect(items[2].defaultValue).toBe('rrrr');
    });

    it('preserves expressionEnabled:false from the item definition on hydration (skills scenario)', async () => {
        // Regression for the skillsTool "Dynamic" toggle: the item definition
        // (integer(SKILL_ID).expressionEnabled(false)) must survive hydration so
        // Property.tsx hides the dynamic/expression toggle. The scalar hydration
        // branch previously hardcoded expressionEnabled: true, clobbering it.
        hoisted.storeState.currentNode = {
            componentName: 'aiAgentUtils',
            metadata: {
                ui: {
                    dynamicPropertyTypes: {
                        'skills[0]': 'INTEGER',
                        'skills[1]': 'INTEGER',
                    },
                },
            },
            parameters: {
                skills: [1, 2],
            },
            workflowNodeName: 'aiAgentUtils_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const {result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'skills',
                property: {
                    controlType: 'ARRAY_BUILDER',
                    items: [
                        {
                            controlType: 'SELECT',
                            expressionEnabled: false,
                            label: 'Skill',
                            name: 'skillId',
                            type: 'INTEGER',
                        },
                    ],
                    name: 'skills',
                    type: 'ARRAY',
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        const items = result.current.arrayItems as Array<{expressionEnabled: boolean}>;

        expect(items).toHaveLength(2);
        expect(items[0].expressionEnabled).toBe(false);
        expect(items[1].expressionEnabled).toBe(false);
    });

    it('re-syncs an item defaultValue from parameters after a save changes it', async () => {
        // Regression for the skills reset: mount hydration runs once, so after a save updates
        // currentNode.parameters the cached defaultValue must re-sync, otherwise the stale
        // value overrides the user's selection and the row appears to revert.
        hoisted.storeState.currentNode = {
            componentName: 'aiAgentUtils',
            metadata: {
                ui: {
                    dynamicPropertyTypes: {
                        'skills[0]': 'INTEGER',
                        'skills[1]': 'INTEGER',
                    },
                },
            },
            parameters: {
                skills: [1057, 1060],
            },
            workflowNodeName: 'aiAgentUtils_1',
        };

        const {useArrayProperty} = await import('../useArrayProperty');

        const {rerender, result} = renderHook(() =>
            useArrayProperty({
                onDeleteClick: vi.fn(),
                path: 'skills',
                property: {
                    controlType: 'ARRAY_BUILDER',
                    items: [{controlType: 'SELECT', name: 'skillId', type: 'INTEGER'}],
                    name: 'skills',
                    type: 'ARRAY',
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any,
            })
        );

        await act(async () => {
            await Promise.resolve();
        });

        let items = result.current.arrayItems as Array<{defaultValue: unknown}>;

        expect(items[0].defaultValue).toBe(1057);

        hoisted.storeState.currentNode = {
            ...hoisted.storeState.currentNode,
            parameters: {skills: [1099, 1060]},
        };

        rerender();

        await act(async () => {
            await Promise.resolve();
        });

        items = result.current.arrayItems as Array<{defaultValue: unknown}>;

        expect(items[0].defaultValue).toBe(1099);
        expect(items[1].defaultValue).toBe(1060);
    });

    describe('workflow changed outside the panel', () => {
        const renderVarArray = async (value: Array<unknown> | undefined) => {
            hoisted.storeState.currentNode = {
                componentName: 'var',
                parameters: value ? {type: 'ARRAY', value} : {type: 'ARRAY'},
                workflowNodeName: 'var_1',
            };

            const {useArrayProperty} = await import('../useArrayProperty');

            const hook = renderHook(() =>
                useArrayProperty({
                    onDeleteClick: vi.fn(),
                    path: 'value',
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    property: {controlType: 'ARRAY_BUILDER', name: 'value', type: 'ARRAY'} as any,
                })
            );

            await act(async () => {
                await Promise.resolve();
            });

            return hook;
        };

        const changeVarArray = async (rerender: () => void, value: Array<unknown> | undefined) => {
            hoisted.storeState.currentNode = {
                ...hoisted.storeState.currentNode,
                parameters: value ? {type: 'ARRAY', value} : {type: 'ARRAY'},
            };

            rerender();

            await act(async () => {
                await Promise.resolve();
            });
        };

        it('adds the item the workflow code editor appended to the array', async () => {
            const {rerender, result} = await renderVarArray(['one']);

            await changeVarArray(rerender, ['changed', 'two']);

            const items = result.current.arrayItems as unknown as Array<{defaultValue: unknown; path: string}>;

            expect(items.map((item) => item.defaultValue)).toEqual(['changed', 'two']);
            expect(items[1].path).toBe('value[1]');
        });

        // The shape of the SSH component's commands: array(COMMANDS).items(string()).
        it('follows an array of strings with a defined item type (SSH commands)', async () => {
            hoisted.storeState.currentNode = {
                componentName: 'ssh',
                parameters: {commands: ['ls -la']},
                workflowNodeName: 'ssh_1',
            };

            const {useArrayProperty} = await import('../useArrayProperty');

            const {rerender, result} = renderHook(() =>
                useArrayProperty({
                    onDeleteClick: vi.fn(),
                    path: 'commands',
                    property: {
                        controlType: 'ARRAY_BUILDER',
                        items: [{controlType: 'TEXT', type: 'STRING'}],
                        name: 'commands',
                        type: 'ARRAY',
                        // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    } as any,
                })
            );

            await act(async () => {
                await Promise.resolve();
            });

            hoisted.storeState.currentNode = {
                ...hoisted.storeState.currentNode,
                parameters: {commands: ['ls -la', 'whoami']},
            };

            rerender();

            await act(async () => {
                await Promise.resolve();
            });

            const items = result.current.arrayItems as unknown as Array<{
                controlType: string;
                defaultValue: unknown;
                path: string;
            }>;

            expect(items.map((item) => item.defaultValue)).toEqual(['ls -la', 'whoami']);
            expect(items[1]).toMatchObject({controlType: 'TEXT', path: 'commands[1]'});
        });

        it('removes the item the workflow code editor deleted from the array', async () => {
            const {rerender, result} = await renderVarArray(['one', 'two', 'three']);

            await changeVarArray(rerender, ['one', 'three']);

            const items = result.current.arrayItems as unknown as Array<{defaultValue: unknown}>;

            expect(items.map((item) => item.defaultValue)).toEqual(['one', 'three']);
        });

        it('removes every item when the array is emptied', async () => {
            const {rerender, result} = await renderVarArray(['one']);

            await changeVarArray(rerender, []);

            expect(result.current.arrayItems).toHaveLength(0);
        });

        // The editor first shows the cached workflow and then the refetched one, so the panel can
        // mount before the array it is about to show exists.
        it('shows the items of an array that arrives after the panel mounted', async () => {
            const {rerender, result} = await renderVarArray(undefined);

            expect(result.current.arrayItems).toHaveLength(0);

            await changeVarArray(rerender, ['pasted']);

            const items = result.current.arrayItems as unknown as Array<{defaultValue: unknown}>;

            expect(items.map((item) => item.defaultValue)).toEqual(['pasted']);
        });

        it('keeps the rendered items when only their values change', async () => {
            const {rerender, result} = await renderVarArray(['one', 'two']);

            const keys = (result.current.arrayItems as unknown as Array<{key: string}>).map((item) => item.key);

            await changeVarArray(rerender, ['one', 'changed']);

            const items = result.current.arrayItems as unknown as Array<{defaultValue: unknown; key: string}>;

            expect(items.map((item) => item.defaultValue)).toEqual(['one', 'changed']);
            expect(items.map((item) => item.key)).toEqual(keys);
        });

        it('keeps an item that was just added in the panel and is not saved yet', async () => {
            const {rerender, result} = await renderVarArray(['one']);

            act(() => result.current.handleAddItemClick({name: '', type: 'STRING'}));

            expect(result.current.arrayItems).toHaveLength(2);

            // Another property of the node is saved before the new item is.
            hoisted.storeState.currentNode = {
                ...hoisted.storeState.currentNode,
                parameters: {other: 'saved', type: 'ARRAY', value: ['one']},
            };

            rerender();

            await act(async () => {
                await Promise.resolve();
            });

            expect(result.current.arrayItems).toHaveLength(2);
        });
    });

    describe('item shapes built from the saved parameters', () => {
        const renderArray = async ({
            dynamicPropertyTypes,
            parameters,
            property,
        }: {
            dynamicPropertyTypes?: Record<string, string>;
            parameters?: Record<string, unknown>;
            property: Record<string, unknown>;
        }) => {
            hoisted.storeState.currentNode = {
                componentName: 'example',
                metadata: dynamicPropertyTypes ? {ui: {dynamicPropertyTypes}} : undefined,
                parameters,
                workflowNodeName: 'example_1',
            };

            const {useArrayProperty} = await import('../useArrayProperty');

            const hook = renderHook(() =>
                useArrayProperty({
                    onDeleteClick: vi.fn(),
                    path: property.name as string,
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    property: {controlType: 'ARRAY_BUILDER', type: 'ARRAY', ...property} as any,
                })
            );

            await act(async () => {
                await Promise.resolve();
            });

            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            return hook.result.current.arrayItems as Array<any>;
        };

        const objectItemDefinitions = [
            {
                name: 'email',
                properties: [
                    {name: 'address', type: 'STRING'},
                    {name: 'retries', type: 'INTEGER'},
                ],
                type: 'OBJECT',
            },
            {name: 'sms', properties: [{name: 'number', type: 'STRING'}], type: 'OBJECT'},
        ];

        it('fills the properties of the item definition an object item names in its type', async () => {
            const arrayItems = await renderArray({
                parameters: {channels: [{address: 'a@example.com', retries: 3, type: 'email'}]},
                property: {items: objectItemDefinitions, name: 'channels'},
            });

            expect(arrayItems).toHaveLength(1);
            expect(arrayItems[0].name).toBe('0');
            expect(arrayItems[0].properties).toEqual([
                {defaultValue: 'a@example.com', expressionEnabled: false, name: 'address', type: 'STRING'},
                {defaultValue: 3, expressionEnabled: true, name: 'retries', type: 'INTEGER'},
            ]);
        });

        it('keeps an object item whose type matches no item definition and skips an empty slot', async () => {
            const arrayItems = await renderArray({
                parameters: {channels: [null, {address: 'b@example.com', type: 'fax'}, 'plain text']},
                property: {items: objectItemDefinitions, name: 'channels'},
            });

            expect(arrayItems).toHaveLength(2);
            expect(arrayItems[0]).toMatchObject({address: 'b@example.com', type: 'fax'});
            expect(arrayItems[0].key).toEqual(expect.any(String));
            expect(arrayItems[1]).toBe('plain text');
        });

        it('builds a sub-property for every key of an object item that has no definition', async () => {
            const arrayItems = await renderArray({
                dynamicPropertyTypes: {'value[0].count': 'INTEGER'},
                parameters: {value: [{count: 2, title: 'first'}]},
                property: {name: 'value'},
            });

            expect(arrayItems).toHaveLength(1);
            expect(arrayItems[0].type).toBe('OBJECT');
            expect(arrayItems[0].properties).toEqual([
                expect.objectContaining({defaultValue: 2, label: 'count', path: 'value[0].count', type: 'INTEGER'}),
                expect.objectContaining({
                    defaultValue: 'first',
                    label: 'title',
                    path: 'value[0].title',
                    type: 'STRING',
                }),
            ]);
        });

        it('shows a boolean item as text and an empty boolean slot as an empty value', async () => {
            const arrayItems = await renderArray({
                dynamicPropertyTypes: {'value[1]': 'BOOLEAN'},
                parameters: {value: [true, null]},
                property: {name: 'value'},
            });

            expect(arrayItems.map((arrayItem) => arrayItem.defaultValue)).toEqual(['true', '']);
            expect(arrayItems.map((arrayItem) => arrayItem.type)).toEqual(['BOOLEAN', 'BOOLEAN']);
        });

        it('labels the items of a conditions array as AND conditions', async () => {
            const arrayItems = await renderArray({
                parameters: {conditions: ['first', 'second']},
                property: {name: 'conditions'},
            });

            expect(arrayItems.map((arrayItem) => arrayItem.label)).toEqual(['AND Condition 0', 'AND Condition 1']);
        });

        it('shows no items while the step has no parameters', async () => {
            const arrayItems = await renderArray({parameters: undefined, property: {name: 'value'}});

            expect(arrayItems).toEqual([]);
        });
    });
});
