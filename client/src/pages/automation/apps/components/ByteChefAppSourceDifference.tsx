import {describeHiddenCharacters, toVisibleSource} from '@/pages/automation/apps/byteChefAppSourceText';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import {Suspense, lazy, useMemo} from 'react';

import type {editor} from 'monaco-editor';

const MonacoDiffEditorWrapper = lazy(() => import('@/shared/components/MonacoDiffEditorWrapper'));

const REVIEW_DIFF_OPTIONS: editor.IDiffEditorConstructionOptions = {
    diffWordWrap: 'on',
    ignoreTrimWhitespace: false,
    stopRenderingLineAfter: -1,
    wordWrap: 'on',
};

interface ByteChefAppSourceDifferenceProps {
    currentSource: string;
    onShown?: () => void;
    previousSource?: string | null;
}

const ByteChefAppSourceDifference = ({currentSource, onShown, previousSource}: ByteChefAppSourceDifferenceProps) => {
    const visibleCurrentSource = useMemo(() => toVisibleSource(currentSource), [currentSource]);

    const visiblePreviousSource = useMemo(() => toVisibleSource(previousSource ?? ''), [previousSource]);

    const hiddenCharacterWarning = describeHiddenCharacters(visibleCurrentSource.hiddenCharacterCount);

    return (
        <>
            {hiddenCharacterWarning && <p className="text-sm text-content-warning-primary">{hiddenCharacterWarning}</p>}

            <div className="h-96 overflow-hidden rounded-md border">
                <Suspense fallback={<MonacoEditorLoader />}>
                    <MonacoDiffEditorWrapper
                        className="size-full"
                        language="typescript"
                        modified={visibleCurrentSource.text}
                        onMount={onShown}
                        options={REVIEW_DIFF_OPTIONS}
                        original={visiblePreviousSource.text}
                    />
                </Suspense>
            </div>
        </>
    );
};

export default ByteChefAppSourceDifference;
