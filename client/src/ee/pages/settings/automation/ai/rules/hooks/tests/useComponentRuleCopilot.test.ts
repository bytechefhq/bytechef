import useComponentRuleCopilot from '@/ee/pages/settings/automation/ai/rules/hooks/useComponentRuleCopilot';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: unknown) => unknown) => selector({ai: {copilot: {enabled: true}}}),
}));

describe('useComponentRuleCopilot', () => {
    beforeEach(() => {
        useCopilotStore.setState({context: {mode: 'ASK', parameters: {}, source: Source.WORKFLOW_EDITOR}} as never);
    });

    it('opens the panel scoped to the component and tool', () => {
        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                ruleLevel: 'ORGANIZATION',
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        const {context} = useCopilotStore.getState();

        expect(result.current.copilotEnabled).toBe(true);
        expect(result.current.copilotPanelOpen).toBe(true);
        expect(context.source).toBe(Source.COMPONENT_RULE);
        expect(context.parameters).toEqual({
            componentName: 'slack',
            ruleLevel: 'ORGANIZATION',
            toolName: 'sendMessage',
        });
    });

    it('contributes the given workspace over the current one', () => {
        const unregister = useCopilotStateContributorRegistry.getState().register(() => ({workspaceId: 1}));

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                workspaceId: 2,
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        expect(useCopilotStateContributorRegistry.getState().contribute()).toMatchObject({workspaceId: 2});

        unregister();
    });

    it('takes one conversation snapshot however often the panel is opened', () => {
        const saveSpy = vi.spyOn(useCopilotStore.getState(), 'saveConversationState');

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
            result.current.openCopilot();
        });

        act(() => {
            result.current.openCopilot();
        });

        expect(saveSpy).toHaveBeenCalledTimes(1);
        expect(result.current.copilotPanelOpen).toBe(true);
    });

    it('restores the prior copilot conversation when the panel closes', () => {
        const restoreSpy = vi.spyOn(useCopilotStore.getState(), 'restoreConversationState');
        const saveSpy = vi.spyOn(useCopilotStore.getState(), 'saveConversationState');

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        const savedToken = saveSpy.mock.results[0]?.value;

        expect(savedToken).toBeTruthy();

        act(() => {
            result.current.handleCopilotClose();
        });

        expect(restoreSpy).toHaveBeenCalledWith(savedToken);
        expect(result.current.copilotPanelOpen).toBe(false);

        act(() => {
            result.current.handleCopilotClose();
        });

        expect(restoreSpy).toHaveBeenCalledTimes(1);
    });

    it('restores the prior copilot conversation when the page is left with the panel open', () => {
        useCopilotStore.setState({
            conversationStack: [],
            messages: [{content: 'editor conversation', role: 'user'}],
        } as never);

        const {result, unmount} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        expect(useCopilotStore.getState().messages).toEqual([]);

        unmount();

        const {context, conversationStack, messages} = useCopilotStore.getState();

        expect(context.source).toBe(Source.WORKFLOW_EDITOR);
        expect(conversationStack).toHaveLength(0);
        expect(messages).toEqual([{content: 'editor conversation', role: 'user'}]);
    });

    it('applies a valid proposed condition', () => {
        const onConditionGenerated = vi.fn();

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated,
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor(
                    'proposeComponentRuleCondition',
                    JSON.stringify({condition: "contains(inputParameters['channel'], 'C05')", valid: true})
                );
        });

        expect(onConditionGenerated).toHaveBeenCalledWith("contains(inputParameters['channel'], 'C05')");
    });

    it('confirms the applied condition without replacing the explanation', () => {
        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated: vi.fn(),
                toolName: 'sendMessage',
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        useCopilotStore.setState({
            messages: [
                {content: 'block the C05 channel', role: 'user'},
                {content: 'It matches messages sent to C05.', role: 'assistant'},
            ],
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor(
                    'proposeComponentRuleCondition',
                    JSON.stringify({condition: "contains(inputParameters['channel'], 'C05')", valid: true})
                );

            useCopilotPostTurnRegistry.getState().runFor(Source.COMPONENT_RULE);
            useCopilotPostTurnRegistry.getState().runFor(Source.COMPONENT_RULE);
        });

        expect(useCopilotStore.getState().messages.map((message) => message.content)).toEqual([
            'block the C05 channel',
            'It matches messages sent to C05.',
            '✓ Applied the condition to the rule editor.',
        ]);
    });

    it('leaves proposals of the page panel alone while its own panel is closed', () => {
        const onConditionGenerated = vi.fn();

        useCopilotStore.setState({messages: []});

        renderHook(() =>
            useComponentRuleCopilot({
                componentName: '',
                currentCondition: '',
                onConditionGenerated,
            })
        );

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor('proposeComponentRuleCondition', JSON.stringify({condition: 'true', valid: true}));

            useCopilotPostTurnRegistry.getState().runFor(Source.COMPONENT_RULE);
        });

        expect(onConditionGenerated).not.toHaveBeenCalled();
        expect(useCopilotStore.getState().messages).toEqual([]);
    });

    it('ignores a proposal the server marked invalid', () => {
        const onConditionGenerated = vi.fn();

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated,
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor(
                    'proposeComponentRuleCondition',
                    JSON.stringify({condition: 'bad(', error: 'nope', valid: false})
                );
        });

        expect(onConditionGenerated).not.toHaveBeenCalled();
    });

    it('ignores a proposal marked valid but with an empty or missing condition', () => {
        const onConditionGenerated = vi.fn();

        const {result} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated,
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor('proposeComponentRuleCondition', JSON.stringify({condition: '', valid: true}));
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor('proposeComponentRuleCondition', JSON.stringify({valid: true}));
        });

        expect(onConditionGenerated).not.toHaveBeenCalled();
    });

    it('stops applying proposals once unmounted', () => {
        const onConditionGenerated = vi.fn();

        const {result, unmount} = renderHook(() =>
            useComponentRuleCopilot({
                componentName: 'slack',
                currentCondition: '',
                onConditionGenerated,
            })
        );

        act(() => {
            result.current.openCopilot();
        });

        act(() => {
            unmount();
        });

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor(
                    'proposeComponentRuleCondition',
                    JSON.stringify({condition: "contains(inputParameters['channel'], 'C05')", valid: true})
                );
        });

        expect(onConditionGenerated).not.toHaveBeenCalled();
    });
});
