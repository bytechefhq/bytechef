import {useEffect} from 'react';

interface StubbedMonacoDiffEditorProps {
    modified: string;
    onMount?: () => void;
    original: string;
}

export const monacoDiffEditorStub = {mounts: true};

const StubbedMonacoDiffEditor = ({modified, onMount, original}: StubbedMonacoDiffEditorProps) => {
    useEffect(() => {
        if (monacoDiffEditorStub.mounts) {
            onMount?.();
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    return (
        <div>
            <pre data-testid="original-source">{original}</pre>

            <pre data-testid="current-source">{modified}</pre>
        </div>
    );
};

export default StubbedMonacoDiffEditor;
