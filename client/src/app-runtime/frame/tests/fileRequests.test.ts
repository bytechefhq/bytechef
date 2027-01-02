import {describe, expect, it, vi} from 'vitest';

import {createFileRequests} from '../files/fileRequests';

import type {FileAnswerType} from '../frameProtocol';

const PLACE = {column: 'photo', rowId: 5, tableKey: 'requests'};

const createTestRequests = () => {
    const post = vi.fn();

    return {post, requests: createFileRequests(post)};
};

const createFailure = (requestId: number): FileAnswerType => ({
    canRetry: true,
    kind: 'fileFailed',
    message: 'x',
    requestId,
    version: 1,
});

describe('createFileRequests', () => {
    it('counts requests of all kinds together from 0', () => {
        const {post, requests} = createTestRequests();

        const file = new File(['a'], 'a.txt');

        requests.start({column: 'photo', file, kind: 'chooseFile', pictures: false, tableKey: 'requests'}, vi.fn());
        requests.start({...PLACE, kind: 'loadPicture'}, vi.fn());
        requests.start({...PLACE, kind: 'saveFile'}, vi.fn());

        expect(post.mock.calls).toEqual([
            [
                {
                    column: 'photo',
                    file,
                    kind: 'chooseFile',
                    pictures: false,
                    requestId: 0,
                    tableKey: 'requests',
                    version: 1,
                },
            ],
            [{...PLACE, kind: 'loadPicture', requestId: 1, version: 1}],
            [{...PLACE, kind: 'saveFile', requestId: 2, version: 1}],
        ]);
        expect(post.mock.calls[0][0].file).toBe(file);
    });

    it('hands each answer to its own request, and nothing after the last one', () => {
        const {post, requests} = createTestRequests();

        const receiveFirst = vi.fn();
        const receiveSecond = vi.fn();

        const {cancel} = requests.start({...PLACE, kind: 'loadPicture'}, receiveFirst);

        requests.start({...PLACE, kind: 'saveFile'}, receiveSecond);

        const progress: FileAnswerType = {
            kind: 'fileProgress',
            percent: 5,
            requestId: 0,
            state: 'sending',
            version: 1,
        };

        requests.receive(progress);
        requests.receive(progress);
        requests.receive(createFailure(0));
        requests.receive(createFailure(0));
        requests.receive(createFailure(9));

        expect(receiveFirst.mock.calls).toEqual([[progress], [progress], [createFailure(0)]]);
        expect(receiveSecond).not.toHaveBeenCalled();

        cancel();

        expect(post).toHaveBeenCalledTimes(2);
    });

    it('cancels a request once and hands over no late answer', () => {
        const {post, requests} = createTestRequests();

        const receive = vi.fn();

        const {cancel} = requests.start({...PLACE, kind: 'loadPicture'}, receive);

        cancel();
        cancel();

        requests.receive(createFailure(0));

        expect(receive).not.toHaveBeenCalled();
        expect(post.mock.calls.slice(1)).toEqual([[{kind: 'cancelFile', requestId: 0, version: 1}]]);
    });

    it('lets a request start another one while it receives its last answer', () => {
        const {post, requests} = createTestRequests();

        const receiveNext = vi.fn();

        requests.start({...PLACE, kind: 'loadPicture'}, () =>
            requests.start({...PLACE, kind: 'loadPicture'}, receiveNext)
        );

        requests.receive(createFailure(0));
        requests.receive(createFailure(1));

        expect(post).toHaveBeenCalledTimes(2);
        expect(receiveNext).toHaveBeenCalledTimes(1);
    });
});
