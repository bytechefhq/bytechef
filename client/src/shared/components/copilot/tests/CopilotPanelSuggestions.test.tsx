import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {CopilotPanelContent} from '@/shared/components/copilot/CopilotPanelImpl';
import {getCopilotSuggestions} from '@/shared/components/copilot/copilotSuggestions';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {type SuggestionConfig} from '@assistant-ui/react';
import {act, render} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    suggestions: [] as Array<SuggestionConfig[] | undefined>,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => ({
        data: {aiDefaultModel: {model: 'claude-sonnet', provider: 'ai.provider.anthropic'}},
        isPending: false,
    }),
    useAiProviderCatalogQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({
    default: () => null,
}));

vi.mock('@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider', () => ({
    CopilotRuntimeProvider: ({children, suggestions}: {children: ReactNode; suggestions?: SuggestionConfig[]}) => {
        hoisted.suggestions.push(suggestions);

        return <>{children}</>;
    },
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: () => null,
}));

const renderPanel = (source?: Source) =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <CopilotPanelContent source={source} />
            </TooltipProvider>
        </MemoryRouter>
    );

const lastSuggestions = () => hoisted.suggestions.at(-1);

const setSource = (source: Source) => useCopilotStore.setState({context: {mode: MODE.ASK, parameters: {}, source}});

describe('CopilotPanelContent suggestions', () => {
    beforeEach(() => {
        hoisted.suggestions = [];

        setSource(Source.WORKFLOW_EDITOR);
    });

    it('passes the workflow editor suggestions in the workflow editor', () => {
        renderPanel();

        expect(lastSuggestions()).toBe(getCopilotSuggestions(Source.WORKFLOW_EDITOR));
    });

    it('passes the suggestions of the source the surface set in the store', () => {
        setSource(Source.JSON_SCHEMA_BUILDER);

        renderPanel();

        expect(lastSuggestions()).toBe(getCopilotSuggestions(Source.JSON_SCHEMA_BUILDER));
        expect(lastSuggestions()).not.toBe(getCopilotSuggestions(Source.WORKFLOW_EDITOR));
    });

    it('prefers the source prop over the store source', () => {
        renderPanel(Source.SCRIPT_CODE_EDITOR);

        expect(lastSuggestions()).toBe(getCopilotSuggestions(Source.SCRIPT_CODE_EDITOR));
    });

    it('passes the suggestions a surface hands the panel over those of its source', () => {
        const surfaceSuggestions = [{label: 'from a brief', prompt: 'Create a skill.', title: 'Create a skill'}];

        render(
            <MemoryRouter>
                <TooltipProvider>
                    <CopilotPanelContent source={Source.SKILLS} suggestions={surfaceSuggestions} />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(lastSuggestions()).toBe(surfaceSuggestions);
    });

    it('switches suggestions when the surface changes the source', () => {
        renderPanel();

        act(() => setSource(Source.SKILLS));

        expect(lastSuggestions()).toBe(getCopilotSuggestions(Source.SKILLS));
    });

    it('passes no suggestions for a source without an entry', () => {
        setSource(Source.DATA_TABLE);

        renderPanel();

        expect(lastSuggestions()).toEqual([]);
    });
});
