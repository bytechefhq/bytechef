vi.mock('@/pages/platform/workflow-editor/utils/saveProperty', () => ({
    default: vi.fn(),
}));

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {workflowEditorProviderTestValue} from '@/pages/platform/workflow-editor/providers/tests/workflowEditorProviderTestValue';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {render} from '@/shared/util/test-utils';
import {act, fireEvent, waitFor} from '@testing-library/react';
import {Slice} from '@tiptap/pm/model';
import {Editor} from '@tiptap/react';
import {ComponentProps, Fragment, StrictMode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyMentionsInput from '../PropertyMentionsInput';

const settle = async () => {
    for (let index = 0; index < 4; index++) {
        await new Promise<void>((resolve) => setTimeout(resolve, 0));
        await Promise.resolve();
    }

    await new Promise<void>((resolve) => setTimeout(resolve, 120));
};

beforeEach(() => {
    useWorkflowDataStore.setState({
        workflow: {id: 'wf-single-pill', nodeNames: []},
    } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);

    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {connectionId: undefined, workflowNodeName: 'test_1'},
        pillTarget: null,
    } as unknown as Partial<ReturnType<typeof useWorkflowNodeDetailsPanelStore.getState>>);
});

const pasteText = (editor: Editor, text: string) =>
    editor.view.pasteText(text, new Event('paste', {cancelable: true}) as ClipboardEvent);

const renderSinglePill = (
    props: Partial<ComponentProps<typeof PropertyMentionsInput>> = {},
    Wrapper: typeof Fragment | typeof StrictMode = Fragment
) => {
    const onValueChange = vi.fn();
    const onSinglePillAbandoned = vi.fn();

    let editor: Editor | null = null;

    const EditorCapture = () => (
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                <PropertyMentionsInput
                    controlType="INTEGER"
                    disableAutoSave
                    expressionEnabled
                    onSinglePillAbandoned={onSinglePillAbandoned}
                    onValueChange={onValueChange}
                    path="parameters.count"
                    ref={(instance) => {
                        editor = instance;
                    }}
                    singlePill
                    type="INTEGER"
                    {...props}
                />
            </WorkflowEditorProvider>
        </TooltipProvider>
    );

    const view = render(
        <Wrapper>
            <EditorCapture />
        </Wrapper>
    );

    return {getEditor: () => editor!, onSinglePillAbandoned, onValueChange, view};
};

describe('single-pill editor', () => {
    it('replaces the pill when another is inserted through the pill target', async () => {
        const {getEditor, onValueChange} = renderSinglePill({value: '${old.pill}'});

        await settle();

        act(() => {
            getEditor().commands.focus();
        });

        await settle();

        act(() => {
            useWorkflowNodeDetailsPanelStore.getState().pillTarget!.insertPill('new.pill');
        });

        await waitFor(() => expect(onValueChange).toHaveBeenLastCalledWith('${new.pill}'));
    });

    it('takes only $ while empty', async () => {
        const {getEditor} = renderSinglePill({value: ''});

        await settle();

        const pressKey = (key: string) => {
            const keyPressEvent = new KeyboardEvent('keypress', {
                bubbles: true,
                cancelable: true,
                charCode: key.charCodeAt(0),
                key,
            });

            getEditor().view.dom.dispatchEvent(keyPressEvent);

            return keyPressEvent.defaultPrevented;
        };

        expect(pressKey('a')).toBe(true);
        expect(pressKey('5')).toBe(true);
        expect(pressKey('$')).toBe(false);
    });

    it('hands = in the empty editor to the formula switch', async () => {
        const onFormulaKey = vi.fn();

        const {getEditor} = renderSinglePill({
            handleInputTypeSwitchButtonClick: onFormulaKey,
            showInputTypeSwitchButton: true,
            value: '',
        });

        await settle();

        const keyPressEvent = new KeyboardEvent('keypress', {bubbles: true, cancelable: true, charCode: 61, key: '='});

        getEditor().view.dom.dispatchEvent(keyPressEvent);

        expect(keyPressEvent.defaultPrevented).toBe(true);
        expect(onFormulaKey).toHaveBeenCalledTimes(1);
        expect(getEditor().getText()).toBe('');
    });

    it('refuses text pasted next to the pill', async () => {
        const {getEditor} = renderSinglePill({value: '${old.pill}'});

        await settle();

        act(() => {
            getEditor().commands.focus('end');
        });

        act(() => {
            pasteText(getEditor(), ' and more');
        });

        await settle();

        expect(getEditor().state.doc.textContent).not.toContain('and more');
        expect(getEditor().getHTML()).toContain('old.pill');
    });

    it('refuses a pill pasted next to the pill', async () => {
        const {getEditor} = renderSinglePill({value: '${old.pill}'});

        await settle();

        act(() => {
            getEditor().commands.focus('end');
        });

        act(() => {
            pasteText(getEditor(), '${new.pill}');
        });

        await settle();

        expect(getEditor().getHTML()).not.toContain('new.pill');
    });

    it('refuses text pasted into the empty editor', async () => {
        const {getEditor} = renderSinglePill({value: ''});

        await settle();

        act(() => {
            getEditor().commands.focus();
        });

        act(() => {
            pasteText(getEditor(), 'abc');
        });

        await settle();

        expect(getEditor().state.doc.textContent).toBe('');
    });

    it('takes a lone pill pasted into the empty editor', async () => {
        const {getEditor, onValueChange} = renderSinglePill({value: ''});

        await settle();

        act(() => {
            getEditor().commands.focus();
        });

        act(() => {
            pasteText(getEditor(), '${new.pill}');
        });

        await waitFor(() => expect(onValueChange).toHaveBeenLastCalledWith('${new.pill}'));
    });

    it('refuses plain text dropped next to the pill', async () => {
        const {getEditor} = renderSinglePill({value: '${old.pill}'});

        await settle();

        const dropEvent = new Event('drop', {bubbles: true, cancelable: true});

        Object.defineProperty(dropEvent, 'dataTransfer', {
            value: {getData: (format: string) => (format === 'text/plain' ? 'dropped' : ''), types: ['text/plain']},
        });

        const handled = getEditor().view.someProp('handleDrop', (handleDrop) =>
            handleDrop(getEditor().view, dropEvent as DragEvent, Slice.empty, false)
        );

        expect(handled).toBe(true);
    });

    it('takes text pasted into a legacy value with text around a pill', async () => {
        const {getEditor} = renderSinglePill({
            controlType: 'TEXT',
            legacyMixed: true,
            singlePill: false,
            type: 'INTEGER',
            value: 'count ${old.pill}',
        });

        await settle();

        act(() => {
            getEditor().commands.focus('end');
        });

        act(() => {
            pasteText(getEditor(), ' more');
        });

        await settle();

        expect(getEditor().state.doc.textContent).toContain(' more');
    });

    it('deletes the pill on Backspace and reports an empty value', async () => {
        const {getEditor, onValueChange} = renderSinglePill({value: '${old.pill}'});

        await settle();

        act(() => {
            getEditor().commands.focus('end');
        });

        await settle();

        fireEvent.keyDown(getEditor().view.dom, {code: 'Backspace', key: 'Backspace', keyCode: 8});

        await waitFor(() => expect(onValueChange).toHaveBeenLastCalledWith(''));

        expect(getEditor().state.doc.textContent).toBe('');
    });

    it('reports an empty value when the pill is deleted', async () => {
        const {getEditor, onValueChange} = renderSinglePill({value: '${old.pill}'});

        await settle();

        act(() => {
            getEditor().commands.clearContent(true);
        });

        await waitFor(() => expect(onValueChange).toHaveBeenLastCalledWith(''));
    });

    it('types the initial input once focus is requested', async () => {
        const {getEditor} = renderSinglePill({focusRequest: {initialInput: '$', token: 1}, value: ''});

        await settle();

        expect(getEditor().state.doc.textContent).toBe('$');
    });

    it('keeps the suggestions of a $ typed on focus open when StrictMode mounts the editor twice', async () => {
        useWorkflowDataStore.setState({
            dataPills: [{id: 'textGeneration_1', value: 'textGeneration_1'}],
        } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);

        const {getEditor} = renderSinglePill({focusRequest: {initialInput: '$', token: 1}, value: ''}, StrictMode);

        await settle();

        expect(getEditor().state.doc.textContent).toBe('$');
        expect(document.querySelector('.property-mentions-suggestion-menu')?.textContent).toContain('textGeneration_1');
    });

    it('reports an abandoned pill entry on blur when no pill was picked', async () => {
        const {getEditor, onSinglePillAbandoned} = renderSinglePill({
            focusRequest: {initialInput: '$', token: 1},
            value: '',
        });

        await settle();

        act(() => {
            getEditor().commands.blur();
        });

        await waitFor(() => expect(onSinglePillAbandoned).toHaveBeenCalledTimes(1));
    });

    it('does not report abandonment when a pill is present', async () => {
        const {getEditor, onSinglePillAbandoned} = renderSinglePill({value: '${a.b}'});

        await settle();

        act(() => {
            getEditor().commands.focus();
            getEditor().commands.blur();
        });

        await settle();

        expect(onSinglePillAbandoned).not.toHaveBeenCalled();
    });
});
