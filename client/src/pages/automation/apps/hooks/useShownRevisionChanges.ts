import {useState} from 'react';

export const formatChangeCount = (changeCount: number) => (changeCount > 1 ? ` (${changeCount} times)` : '');

const useShownRevisionChanges = (revision: string | undefined, subject?: string) => {
    const [shownRevision, setShownRevision] = useState({changeCount: 0, revision, subject});

    if (subject !== shownRevision.subject) {
        setShownRevision({changeCount: 0, revision, subject});
    } else if (revision !== undefined && revision !== shownRevision.revision) {
        const replaced = shownRevision.revision !== undefined;

        setShownRevision({changeCount: shownRevision.changeCount + (replaced ? 1 : 0), revision, subject});
    }

    return shownRevision.changeCount;
};

export default useShownRevisionChanges;
