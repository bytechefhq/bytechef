import {describe, expect, it} from 'vitest';

import isClusterRootOperation from '../isClusterRootOperation';

const waitDefinition = {
    actionClusterElementTypes: {
        afterTimeInterval: [],
        askAndWait: ['APPROVAL_CHANNELS'],
        untilDateTime: [],
    },
    clusterRoot: true,
};

describe('isClusterRootOperation', () => {
    it('treats only Ask and Wait as a cluster root', () => {
        expect(isClusterRootOperation(waitDefinition, 'afterTimeInterval')).toBe(false);
        expect(isClusterRootOperation(waitDefinition, 'askAndWait')).toBe(true);
    });

    it('treats an operation that is not listed as a cluster root', () => {
        expect(isClusterRootOperation(waitDefinition, 'requestApproval')).toBe(true);
    });

    it('treats every operation of a component without the list as a cluster root', () => {
        expect(isClusterRootOperation({clusterRoot: true}, 'chat')).toBe(true);
        expect(isClusterRootOperation({actionClusterElementTypes: undefined, clusterRoot: true}, 'chat')).toBe(true);
    });

    it('treats a component without an operation as a cluster root when the component is one', () => {
        expect(isClusterRootOperation(waitDefinition)).toBe(true);
    });

    it('never treats an operation of a component that is not a cluster root as one', () => {
        expect(isClusterRootOperation({actionClusterElementTypes: {send: ['X']}, clusterRoot: false}, 'send')).toBe(
            false
        );
        expect(isClusterRootOperation({}, 'send')).toBe(false);
    });
});
