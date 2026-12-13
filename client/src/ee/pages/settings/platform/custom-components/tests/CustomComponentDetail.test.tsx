import {
    getCompletionContext,
    unregisterCompletionContext,
} from '@/shared/components/monaco/completion/completionContextRegistry';
import {CustomComponentLanguage, CustomComponentStatus} from '@/shared/middleware/graphql';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {act, fireEvent, render, resetAll, screen} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import CustomComponentDetail from '../CustomComponentDetail';

const hoisted = vi.hoisted(() => ({
    mockNavigate: vi.fn(),
    mockUseCustomComponentDefinitionQuery: vi.fn(),
    mockUseCustomComponentQuery: vi.fn(),
    mockUseCustomComponentSourceQuery: vi.fn(),
    mockUsePublishCustomComponentMutation: vi.fn(),
    mockUseUpdateCustomComponentSourceMutation: vi.fn(),
}));

vi.mock('react-router-dom', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('react-router-dom');

    return {
        ...actual,
        useNavigate: () => hoisted.mockNavigate,
    };
});

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCustomComponentDefinitionQuery: hoisted.mockUseCustomComponentDefinitionQuery,
        useCustomComponentQuery: hoisted.mockUseCustomComponentQuery,
        useCustomComponentSourceQuery: hoisted.mockUseCustomComponentSourceQuery,
        usePublishCustomComponentMutation: hoisted.mockUsePublishCustomComponentMutation,
        useUpdateCustomComponentSourceMutation: hoisted.mockUseUpdateCustomComponentSourceMutation,
    };
});

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({
        defaultLanguage,
        onChange,
        onMount,
        value,
    }: {
        defaultLanguage: string;
        onChange: (value: string | undefined) => void;
        onMount: (editor: {getModel: () => unknown}) => void;
        value: string;
    }) => (
        <div data-language={defaultLanguage} data-testid="monaco-editor-mock">
            <button onClick={() => onChange('edited content')} type="button">
                Edit
            </button>

            <button onClick={() => onChange('newer content')} type="button">
                Edit again
            </button>

            <button
                onClick={() => onMount({getModel: () => ({uri: {toString: () => 'inmemory://test'}})})}
                type="button"
            >
                Mount
            </button>

            {value}
        </div>
    ),
}));

const renderDetail = (id: string) =>
    render(
        <MemoryRouter initialEntries={[`/custom-components/${id}`]}>
            <Routes>
                <Route element={<CustomComponentDetail />} path="/custom-components/:id" />
            </Routes>
        </MemoryRouter>
    );

beforeEach(() => {
    hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({data: undefined, error: null, isLoading: false});
    hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({data: undefined, error: null, isLoading: false});
    hoisted.mockUsePublishCustomComponentMutation.mockReturnValue({isPending: false, mutate: vi.fn()});
    hoisted.mockUseUpdateCustomComponentSourceMutation.mockReturnValue({isPending: false, mutate: vi.fn()});
});

afterEach(() => {
    useSourceDraftStore.getState().reset();
    unregisterCompletionContext('inmemory://test');
    resetAll();
    vi.clearAllMocks();
});

describe('CustomComponentDetail', () => {
    it('registers a custom component completion context for a Ruby component', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Ruby,
                    name: 'my-component',
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'puts 1'},
            error: null,
            isLoading: false,
        });

        renderDetail('1');

        fireEvent.click(await screen.findByRole('button', {name: 'Mount'}));

        expect(getCompletionContext('inmemory://test')).toEqual({kind: 'customComponent', language: 'ruby'});
    });

    it('renders an editable Monaco editor for a non-Java custom component', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'console.log("hi");'},
            error: null,
            isLoading: false,
        });

        renderDetail('1');

        const editor = await screen.findByTestId('monaco-editor-mock');

        expect(editor).toHaveAttribute('data-language', 'javascript');
        expect(editor).toHaveTextContent('console.log("hi");');
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('renders a read-only definition view for a Java custom component without an editor', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 2,
                    description: 'A Java component',
                    enabled: true,
                    id: '2',
                    language: CustomComponentLanguage.Java,
                    name: 'my-java-component',
                    title: 'My Java Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentDefinitionQuery.mockReturnValue({
            data: {
                customComponentDefinition: {
                    actions: [{description: null, name: 'doSomething', title: 'Do Something'}],
                    triggers: [],
                },
            },
            error: null,
            isLoading: false,
        });

        renderDetail('2');

        expect(await screen.findByText('Do Something')).toBeInTheDocument();
        expect(screen.queryByTestId('monaco-editor-mock')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument();
    });

    it('shows a Publish button enabled only when the component is a clean draft', async () => {
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'console.log("hi");'},
            error: null,
            isLoading: false,
        });

        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Draft,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });

        const cleanDraftRender = renderDetail('1');

        expect(await screen.findByRole('button', {name: 'Publish'})).toBeEnabled();

        cleanDraftRender.unmount();

        const dirtyDraftRender = renderDetail('1');

        await screen.findByTestId('monaco-editor-mock');

        fireEvent.click(screen.getByRole('button', {name: 'Edit'}));

        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();

        dirtyDraftRender.unmount();

        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Published,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });

        renderDetail('1');

        expect(await screen.findByRole('button', {name: 'Publish'})).toBeDisabled();
    });

    it('keeps edits made while a save is in flight', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Draft,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'console.log("hi");'},
            error: null,
            isLoading: false,
        });

        const mutate = vi.fn();
        let onSuccess: ((result: unknown, variables: unknown) => void) | undefined;

        hoisted.mockUseUpdateCustomComponentSourceMutation.mockImplementation(
            (options: {onSuccess?: (result: unknown, variables: unknown) => void}) => {
                onSuccess = options?.onSuccess;

                return {isPending: false, mutate};
            }
        );

        const detailRender = renderDetail('1');

        await screen.findByTestId('monaco-editor-mock');

        fireEvent.click(screen.getByRole('button', {name: 'Edit'}));
        fireEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(mutate).toHaveBeenCalledWith({content: 'edited content', id: '1'});

        fireEvent.click(screen.getByRole('button', {name: 'Edit again'}));

        act(() => {
            onSuccess?.({updateCustomComponentSource: {id: '1'}}, {content: 'edited content', id: '1'});
        });

        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'edited content'},
            error: null,
            isLoading: false,
        });

        detailRender.rerender(
            <MemoryRouter initialEntries={['/custom-components/1']}>
                <Routes>
                    <Route element={<CustomComponentDetail />} path="/custom-components/:id" />
                </Routes>
            </MemoryRouter>
        );

        expect(screen.getByTestId('monaco-editor-mock')).toHaveTextContent('newer content');
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('navigates to the new draft when saving a published component returns a different id', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Published,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'console.log("hi");'},
            error: null,
            isLoading: false,
        });

        let onSuccess: ((result: unknown, variables: unknown) => void) | undefined;

        hoisted.mockUseUpdateCustomComponentSourceMutation.mockImplementation(
            (options: {onSuccess?: (result: unknown, variables: unknown) => void}) => {
                onSuccess = options?.onSuccess;

                return {isPending: false, mutate: vi.fn()};
            }
        );

        renderDetail('1');

        await screen.findByTestId('monaco-editor-mock');

        onSuccess?.({updateCustomComponentSource: {id: '99'}}, {content: 'console.log("hi");', id: '1'});

        expect(hoisted.mockNavigate).toHaveBeenCalledWith('/custom-components/99');
    });

    it('reports the new draft id instead of navigating when the detail is mounted with a component id', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Published,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'console.log("hi");'},
            error: null,
            isLoading: false,
        });

        let onSuccess: ((result: unknown, variables: unknown) => void) | undefined;

        hoisted.mockUseUpdateCustomComponentSourceMutation.mockImplementation(
            (options: {onSuccess?: (result: unknown, variables: unknown) => void}) => {
                onSuccess = options?.onSuccess;

                return {isPending: false, mutate: vi.fn()};
            }
        );

        const onCustomComponentIdChange = vi.fn();

        render(
            <MemoryRouter>
                <CustomComponentDetail customComponentId="1" onCustomComponentIdChange={onCustomComponentIdChange} />
            </MemoryRouter>
        );

        await screen.findByTestId('monaco-editor-mock');

        onSuccess?.({updateCustomComponentSource: {id: '99'}}, {content: 'console.log("hi");', id: '1'});

        expect(onCustomComponentIdChange).toHaveBeenCalledWith('99');
        expect(hoisted.mockNavigate).not.toHaveBeenCalled();
    });

    it('restores unsaved code when the detail mounts again with drafts kept', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Draft,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'saved content'},
            error: null,
            isLoading: false,
        });

        const firstRender = render(
            <MemoryRouter>
                <CustomComponentDetail customComponentId="1" keepUnsavedDraft />
            </MemoryRouter>
        );

        fireEvent.click(await screen.findByRole('button', {name: 'Edit'}));

        expect(useSourceDraftStore.getState().drafts['customComponent:1']).toEqual({content: 'edited content'});

        firstRender.unmount();

        render(
            <MemoryRouter>
                <CustomComponentDetail customComponentId="1" keepUnsavedDraft />
            </MemoryRouter>
        );

        expect(await screen.findByTestId('monaco-editor-mock')).toHaveTextContent('edited content');
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('moves the draft to the new draft id when a save is followed by more edits', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Published,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'saved content'},
            error: null,
            isLoading: false,
        });

        let onSuccess: ((result: unknown, variables: unknown) => void) | undefined;

        hoisted.mockUseUpdateCustomComponentSourceMutation.mockImplementation(
            (options: {onSuccess?: (result: unknown, variables: unknown) => void}) => {
                onSuccess = options?.onSuccess;

                return {isPending: false, mutate: vi.fn()};
            }
        );

        render(
            <MemoryRouter>
                <CustomComponentDetail customComponentId="1" keepUnsavedDraft onCustomComponentIdChange={vi.fn()} />
            </MemoryRouter>
        );

        fireEvent.click(await screen.findByRole('button', {name: 'Edit'}));
        fireEvent.click(screen.getByRole('button', {name: 'Save'}));
        fireEvent.click(screen.getByRole('button', {name: 'Edit again'}));

        act(() => {
            onSuccess?.({updateCustomComponentSource: {id: '2'}}, {content: 'edited content', id: '1'});
        });

        expect(useSourceDraftStore.getState().drafts).toEqual({'customComponent:2': {content: 'newer content'}});
    });

    it('clears the draft when the latest code is saved', async () => {
        hoisted.mockUseCustomComponentQuery.mockReturnValue({
            data: {
                customComponent: {
                    componentVersion: 1,
                    description: null,
                    enabled: true,
                    id: '1',
                    language: CustomComponentLanguage.Javascript,
                    name: 'my-component',
                    status: CustomComponentStatus.Draft,
                    title: 'My Component',
                },
            },
            error: null,
            isLoading: false,
        });
        hoisted.mockUseCustomComponentSourceQuery.mockReturnValue({
            data: {customComponentSource: 'saved content'},
            error: null,
            isLoading: false,
        });

        let onSuccess: ((result: unknown, variables: unknown) => void) | undefined;

        hoisted.mockUseUpdateCustomComponentSourceMutation.mockImplementation(
            (options: {onSuccess?: (result: unknown, variables: unknown) => void}) => {
                onSuccess = options?.onSuccess;

                return {isPending: false, mutate: vi.fn()};
            }
        );

        render(
            <MemoryRouter>
                <CustomComponentDetail customComponentId="1" keepUnsavedDraft />
            </MemoryRouter>
        );

        fireEvent.click(await screen.findByRole('button', {name: 'Edit'}));
        fireEvent.click(screen.getByRole('button', {name: 'Save'}));

        act(() => {
            onSuccess?.({updateCustomComponentSource: {id: '1'}}, {content: 'edited content', id: '1'});
        });

        expect(useSourceDraftStore.getState().drafts).toEqual({});
    });
});
