import {ensureMonacoConfigured, isMonacoConfigured} from '@/shared/components/monacoSetup';
import {render, waitFor} from '@/shared/util/test-utils';
import {useEffect} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import MonacoDiffEditorWrapper from '../MonacoDiffEditorWrapper';

const hoisted = vi.hoisted(() => {
    const calls: string[] = [];

    const diffEditor = {
        getModel: vi.fn(() => ({
            modified: {dispose: vi.fn(() => calls.push('modified.dispose'))},
            original: {dispose: vi.fn(() => calls.push('original.dispose'))},
        })),
        setModel: vi.fn((model: unknown) => calls.push(`setModel(${model === null ? 'null' : 'model'})`)),
    };

    return {calls, diffEditor, diffEditorProps: [] as Array<Record<string, unknown>>};
});

vi.mock('@monaco-editor/react', () => ({
    DiffEditor: (props: {onMount?: (editor: unknown) => void} & Record<string, unknown>) => {
        hoisted.diffEditorProps.push(props);

        useEffect(() => {
            props.onMount?.(hoisted.diffEditor);
            // eslint-disable-next-line react-hooks/exhaustive-deps
        }, []);

        return <div data-testid="mock-diff-editor" />;
    },
}));

vi.mock('@/shared/components/monacoSetup', () => ({
    ensureMonacoConfigured: vi.fn(() => Promise.resolve()),
    getMonacoInstance: vi.fn(() => undefined),
    isMonacoConfigured: vi.fn(() => true),
}));

describe('MonacoDiffEditorWrapper', () => {
    beforeEach(() => {
        hoisted.calls.length = 0;
        hoisted.diffEditorProps.length = 0;
    });

    it('keeps the models for the wrapper to dispose', () => {
        render(<MonacoDiffEditorWrapper language="json" modified="{}" original="{}" />);

        expect(hoisted.diffEditorProps[0]).toMatchObject({
            keepCurrentModifiedModel: true,
            keepCurrentOriginalModel: true,
        });
    });

    it('resets the editor model before disposing the models on unmount', () => {
        const {unmount} = render(<MonacoDiffEditorWrapper language="json" modified="{}" original="{}" />);

        expect(hoisted.calls).toEqual([]);

        unmount();

        expect(hoisted.calls).toEqual(['setModel(null)', 'original.dispose', 'modified.dispose']);
    });

    it('reports that the editor could not be loaded', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});

        vi.mocked(isMonacoConfigured).mockReturnValueOnce(false);
        vi.mocked(ensureMonacoConfigured).mockRejectedValueOnce(new Error('No chunk'));

        const onLoadError = vi.fn();

        render(<MonacoDiffEditorWrapper language="json" modified="{}" onLoadError={onLoadError} original="{}" />);

        await waitFor(() => expect(onLoadError).toHaveBeenCalledTimes(1));
    });

    it('uses the default options when none are given', () => {
        render(<MonacoDiffEditorWrapper language="json" modified="{}" original="{}" />);

        expect(hoisted.diffEditorProps[0].options).toEqual({
            minimap: {enabled: false},
            originalEditable: false,
            readOnly: true,
            renderSideBySide: true,
        });
    });

    it('adds the given options to the defaults', () => {
        render(
            <MonacoDiffEditorWrapper
                language="typescript"
                modified="b"
                options={{ignoreTrimWhitespace: false, stopRenderingLineAfter: -1}}
                original="a"
            />
        );

        expect(hoisted.diffEditorProps[0].options).toEqual({
            ignoreTrimWhitespace: false,
            minimap: {enabled: false},
            originalEditable: false,
            readOnly: true,
            renderSideBySide: true,
            stopRenderingLineAfter: -1,
        });
    });
});
