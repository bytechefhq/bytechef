import {useEffect} from 'react';

interface StubbedMonacoDiffEditorProps {
    modified: string;
    onMount?: () => void;
    original: string;
}

export const monacoDiffEditorStub = {fails: false, mounts: true};

const StubbedMonacoDiffEditor = ({modified, onMount, original}: StubbedMonacoDiffEditorProps) => {
    if (monacoDiffEditorStub.fails) {
        throw new Error('The editor could not be loaded');
    }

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
