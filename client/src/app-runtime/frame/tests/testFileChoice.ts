import {fireEvent} from '@testing-library/dom';
import {vi} from 'vitest';

import type {FileFieldDescriptionI} from '../../worker/protocol';

export const FILE_FIELD: FileFieldDescriptionI = {
    attempt: 0,
    canceled: 0,
    column: 'photo',
    descriptionIds: 'r1hint r1status',
    hasValue: false,
    isDisabled: false,
    isInvalid: false,
    isPictures: false,
    labelId: 'r1legend',
    labelText: 'Photo',
    required: false,
    tableKey: 'requests',
};

export const UPLOAD = {isPicture: true, name: 'cat.jpg', size: 5, type: 'image/jpeg', uploadId: 'upload-1'};

export function describeFileField(changes: Record<string, unknown> = {}) {
    return JSON.stringify({...FILE_FIELD, ...changes});
}

export function installTestFileChoice() {
    const chosenFiles = new WeakMap<HTMLInputElement, File[]>();

    vi.spyOn(HTMLInputElement.prototype, 'files', 'get').mockImplementation(function (this: HTMLInputElement) {
        return (chosenFiles.get(this) || []) as unknown as FileList;
    });

    const {set} = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!;

    vi.spyOn(HTMLInputElement.prototype, 'value', 'set').mockImplementation(function (this: HTMLInputElement, value) {
        chosenFiles.delete(this);

        set!.call(this, value);
    });

    return {
        choose: (input: HTMLInputElement, ...files: File[]) => {
            chosenFiles.set(input, files);

            fireEvent.input(input);
            fireEvent.change(input);
        },
    };
}
