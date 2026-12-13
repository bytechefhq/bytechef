import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {readLastUsedModel, writeLastUsedModel} from '@/shared/components/ai/model-picker/lastUsedModel';
import {CopilotPanelContent} from '@/shared/components/copilot/CopilotPanelImpl';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    catalog: undefined as unknown,
    environmentsWithProvider: undefined as string[] | undefined,
    pickerProps: [] as Array<{environment: number; selectedModel: string | null; selectedProvider: string | null}>,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: ({environment}: {environment: string}) => ({
        data: {
            aiDefaultModel:
                !hoisted.environmentsWithProvider || hoisted.environmentsWithProvider.includes(environment)
                    ? {model: 'claude-sonnet', provider: 'ai.provider.anthropic'}
                    : null,
        },
        isPending: false,
    }),
    useAiProviderCatalogQuery: ({environment}: {environment: string}) => ({
        data: hoisted.environmentsWithProvider
            ? {
                  aiProviderCatalog: [
                      {
                          enabled: hoisted.environmentsWithProvider.includes(environment),
                          key: 'ai.provider.anthropic',
                          models: [{name: 'claude-sonnet'}],
                          supportsModelById: false,
                      },
                  ],
              }
            : hoisted.catalog,
    }),
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({
    default: (props: {environment: number; selectedModel: string | null; selectedProvider: string | null}) => {
        hoisted.pickerProps.push(props);

        return null;
    },
}));

vi.mock('@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider', () => ({
    CopilotRuntimeProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: ({leadingComposerActions}: {leadingComposerActions?: ReactNode}) => <>{leadingComposerActions}</>,
}));

const DEVELOPMENT = 0;
const PRODUCTION = 2;
const WORKSPACE_ID = 1049;

const catalogOffering = (modelName: string) => ({
    aiProviderCatalog: [
        {
            enabled: true,
            key: 'ai.provider.openAi',
            models: [{name: modelName}],
            supportsModelById: false,
        },
    ],
});

const renderPanel = () =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <CopilotPanelContent />
            </TooltipProvider>
        </MemoryRouter>
    );

const lastPickerProps = () => hoisted.pickerProps.at(-1);

describe('CopilotPanelContent model picker', () => {
    beforeEach(() => {
        hoisted.catalog = undefined;
        hoisted.environmentsWithProvider = undefined;
        hoisted.pickerProps = [];

        localStorage.clear();

        useWorkspaceStore.setState({currentWorkspaceId: WORKSPACE_ID});
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT});

        useCopilotStore.setState({
            context: {mode: MODE.ASK, parameters: {}, source: Source.ASSET_FILE},
            selectedLlmModel: null,
            selectedLlmProvider: null,
        });

        writeLastUsedModel(WORKSPACE_ID, 'ai.provider.openAi', 'gpt-4o');
    });

    it('shows the remembered model when the catalog still offers it', () => {
        hoisted.catalog = catalogOffering('gpt-4o');

        renderPanel();

        expect(lastPickerProps()).toMatchObject({selectedModel: 'gpt-4o', selectedProvider: 'ai.provider.openAi'});
    });

    it('shows the default instead of a remembered model the catalog no longer offers, without forgetting it', () => {
        hoisted.catalog = catalogOffering('gpt-5');

        renderPanel();

        expect(lastPickerProps()).toMatchObject({selectedModel: null, selectedProvider: null});
        expect(readLastUsedModel(WORKSPACE_ID)).toEqual({model: 'gpt-4o', provider: 'ai.provider.openAi'});
    });

    it('shows the default while the catalog has not loaded', () => {
        renderPanel();

        expect(lastPickerProps()).toMatchObject({selectedModel: null, selectedProvider: null});
    });

    it('shows a model the user picked in this conversation as it is', () => {
        useCopilotStore.setState({selectedLlmModel: 'o3', selectedLlmProvider: 'ai.provider.openAi'});

        renderPanel();

        expect(lastPickerProps()).toMatchObject({selectedModel: 'o3', selectedProvider: 'ai.provider.openAi'});
    });

    it('uses the environment of the open item, not the one selected in the toolbar', () => {
        hoisted.environmentsWithProvider = [String(PRODUCTION)];

        useCopilotStore.setState({
            context: {environmentId: PRODUCTION, mode: MODE.ASK, parameters: {}, source: Source.ASSET_FILE},
        });

        renderPanel();

        expect(screen.queryByText(/No AI provider/)).toBeNull();
        expect(lastPickerProps()).toMatchObject({environment: PRODUCTION});
    });

    it('shows that no provider is enabled when only the environment selected in the toolbar has one', () => {
        hoisted.environmentsWithProvider = [String(DEVELOPMENT)];

        useCopilotStore.setState({
            context: {environmentId: PRODUCTION, mode: MODE.ASK, parameters: {}, source: Source.ASSET_FILE},
        });

        renderPanel();

        expect(screen.getByText(/No AI provider/)).toBeInTheDocument();
        expect(lastPickerProps()).toBeUndefined();
    });
});
