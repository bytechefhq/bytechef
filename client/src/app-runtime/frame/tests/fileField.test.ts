import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {isPersonEvent} from '../personEvents';
import {UPLOAD, describeFileField, installTestFileChoice} from './testFileChoice';
import {createTestRenderer} from './testRenderer';

import type {FileAnswerType} from '../frameProtocol';

vi.mock('../personEvents', () => ({isPersonEvent: vi.fn()}));

type AnswerWithoutPlaceType = FileAnswerType extends infer AnswerType
    ? AnswerType extends FileAnswerType
        ? Omit<AnswerType, 'requestId' | 'version'>
        : never
    : never;

const BUSY_MESSAGE = 'Wait until the file for "Photo" is uploaded.';
const FAILED_MESSAGE = 'The file for "Photo" was not uploaded. Try again, or click Cancel to save without it.';
const FINAL_MESSAGE = 'The file for "Photo" was not uploaded. Choose another one, or click Cancel to save without it.';
const INVALID_ERROR = {
    kind: 'renderError',
    message: 'The description of the file field is not valid.',
    op: 'attributes',
    version: 1,
};

describe('the file field', () => {
    let choice: ReturnType<typeof installTestFileChoice>;

    beforeEach(() => {
        vi.mocked(isPersonEvent).mockReturnValue(true);

        choice = installTestFileChoice();
    });

    afterEach(() => {
        vi.restoreAllMocks();

        document.body.replaceChildren();
    });

    const createFile = (name = 'cat.jpg', content = 'bytes') => new File([content], name);

    const drawField = (changes: Record<string, unknown> = {}) => {
        const frame = createTestRenderer();

        const container = frame.drawElement('filefield', {fileField: describeFileField(changes)});

        const getInput = () => container.querySelector('input')!;

        return {
            ...frame,
            answer: (answer: AnswerWithoutPlaceType, requestId = frame.fileMessages.at(-1)!.requestId) =>
                frame.fileRequests.receive({...answer, requestId, version: 1} as FileAnswerType),
            choose: (...files: File[]) => choice.choose(getInput(), ...files),
            container,
            describe: (nextChanges: Record<string, unknown>) =>
                frame.draw([['attributes', 1, {fileField: describeFileField({...changes, ...nextChanges})}]]),
            fail: (canRetry: boolean, message = 'Broken') =>
                frame.fileRequests.receive({
                    canRetry,
                    kind: 'fileFailed',
                    message,
                    requestId: frame.fileMessages.at(-1)!.requestId,
                    version: 1,
                }),
            getDetails: () => frame.fileEvents.map(([, detail]) => detail),
            getInput,
            getText: () => container.textContent,
        };
    };

    describe('description', () => {
        it('draws one real file input over a box with a text', () => {
            const {container, getInput, getText, messages} = drawField();

            const input = getInput();
            const box = container.querySelector('.file-field-box')!;

            expect(input.type).toBe('file');
            expect(input.nextElementSibling).toBe(box);
            expect(getText()).toBe('Choose a file');
            expect(input.getAttribute('aria-labelledby')).toBe(`app-id-r1legend ${box.id}`);
            expect(input.getAttribute('aria-describedby')).toBe('app-id-r1hint app-id-r1status');
            expect(box.id).not.toMatch(/^app-id-/);
            expect(box.getAttribute('aria-hidden')).toBe('true');
            expect(input.getAttributeNames().sort()).toEqual(
                ['aria-describedby', 'aria-labelledby', 'class', 'type'].sort()
            );
            expect(messages).toEqual([]);
        });

        it('says what can be chosen', () => {
            const {describe, getInput, getText} = drawField({isPictures: true});

            expect(getText()).toBe('Choose a picture');
            expect(getInput().accept).toBe('image/jpeg,image/png,image/webp');

            describe({hasValue: true, isPictures: true});

            expect(getText()).toBe('Choose another file');

            describe({isPictures: false});

            expect(getInput().hasAttribute('accept')).toBe(false);
        });

        it('takes its other states from the description', () => {
            const {describe, getInput} = drawField({isDisabled: true, required: true});

            expect(getInput()).toBeDisabled();
            expect(getInput().required).toBe(true);

            describe({hasValue: true, isDisabled: false, required: true});

            expect(getInput()).toBeEnabled();
            expect(getInput().required).toBe(false);
        });

        it('says that its value is not valid', () => {
            const {describe, getInput} = drawField({isInvalid: true});

            expect(getInput()).toHaveAttribute('aria-invalid', 'true');

            describe({isInvalid: false});

            expect(getInput()).not.toHaveAttribute('aria-invalid');
        });

        it.each([
            ['no text', undefined],
            ['a number', 5],
            ['text that is no JSON', '{'],
            ['a list', '[]'],
            ['null', 'null'],
            ['an unknown field', describeFileField({purpose: 'SAVE'})],
            ['multiple', describeFileField({multiple: true})],
            ['webkitdirectory', describeFileField({webkitdirectory: true})],
            ['a field named __proto__', describeFileField().replace('{', '{"__proto__":{},')],
            ['a missing field', describeFileField({attempt: undefined})],
            ['a counter below 0', describeFileField({attempt: -1})],
            ['a counter that is no whole number', describeFileField({canceled: 0.5})],
            ['a column that is no text', describeFileField({column: 5})],
            ['an empty column', describeFileField({column: ''})],
            ['a column with 1,001 characters', describeFileField({column: 'a'.repeat(1001)})],
            ['a table with 1,001 characters', describeFileField({tableKey: 'a'.repeat(1001)})],
            ['a flag that is no boolean', describeFileField({isPictures: 'true'})],
            ['an id with a space', describeFileField({labelId: 'a b'})],
            ['no id of the label', describeFileField({labelId: ''})],
            ['too many ids', describeFileField({descriptionIds: 'a '.repeat(501)})],
            ['a label that is no text', describeFileField({labelText: null})],
            ['a text above 5,000 characters', describeFileField({labelText: 'a'.repeat(5000)})],
        ])('reports %s once and shows no field', (name, fileField) => {
            const frame = createTestRenderer();

            const container = frame.drawElement('filefield', {fileField});

            frame.draw([['attributes', 1, {fileField}]]);

            expect(container).toBeEmptyDOMElement();
            expect(frame.messages).toEqual([INVALID_ERROR]);
        });

        it('takes names with 1,000 characters', () => {
            const {getInput, messages} = drawField({column: 'a'.repeat(1000), tableKey: 'b'.repeat(1000)});

            expect(getInput()).toBeInTheDocument();
            expect(messages).toEqual([]);
        });

        it('takes a shown field away with its upload when the next description is wrong, and shows the next right one', () => {
            const {choose, container, describe, fileMessages, getDetails, getInput} = drawField();

            choose(createFile());

            describe({multiple: true});

            expect(container).toBeEmptyDOMElement();
            expect(fileMessages.at(-1)).toEqual({kind: 'cancelFile', requestId: 0, version: 1});
            expect(getDetails().at(-1)).toEqual({state: 'canceled'});

            describe({attempt: 9, canceled: 9});

            expect(getInput()).toBeInTheDocument();
            expect(fileMessages).toHaveLength(2);
        });

        it('takes no other attribute', () => {
            const frame = createTestRenderer();

            const container = frame.drawElement('filefield', {
                className: 'app-backdrop',
                fileField: describeFileField(),
                multiple: true,
                style: {opacity: 0},
            });

            expect(container.className).toBe('file-field');
            expect(container.hasAttribute('style')).toBe(false);
            expect(container.querySelector('input')!.multiple).toBe(false);
            expect(frame.getErrors().map(({message}) => message)).toEqual([
                "The attribute 'className' is not available in a file field.",
                "The attribute 'multiple' is not available in a file field.",
                "The attribute 'style' is not available in a file field.",
            ]);
        });

        it('is no attribute of another element, and an input of type file stays refused', () => {
            const frame = createTestRenderer();

            expect(frame.drawElement('p', {fileField: describeFileField()})).toBeEmptyDOMElement();

            const input = frame.drawElement('input', {type: 'file'}, 2) as HTMLInputElement;

            expect(input.type).toBe('text');
            expect(frame.getErrors()).toHaveLength(2);
        });

        it('refuses a child and a place inside a list, a text or a label', () => {
            const frame = drawField();

            const {innerHTML} = frame.container;

            frame.draw([
                ['create', 2, 'p'],
                ['append', 1, 2],
            ]);

            for (const [index, tag] of ['select', 'option', 'textarea', 'label'].entries()) {
                frame.draw([
                    ['create', index + 10, tag],
                    ['append', index + 10, 1],
                ]);
            }

            expect(frame.container.innerHTML).toBe(innerHTML);
            expect(frame.container.parentElement).toBe(frame.root);
            expect(frame.getErrors().map(({message}) => message)).toEqual([
                'A file field cannot have children.',
                "A file field cannot be inside the element 'select'.",
                "A file field cannot be inside the element 'option'.",
                "A file field cannot be inside the element 'textarea'.",
                "A file field cannot be inside the element 'label'.",
            ]);
        });

        it('refuses a label around a block that holds a file field', () => {
            const {container, draw, getErrors} = drawField();

            draw([
                ['create', 2, 'div'],
                ['append', 0, 2],
                ['append', 2, 1],
                ['create', 3, 'label'],
                ['append', 0, 3],
                ['create', 4, 'span'],
                ['append', 3, 4],
                ['append', 4, 2],
            ]);

            expect(container.closest('label')).toBeNull();
            expect(getErrors().map(({message}) => message)).toEqual([
                "A file field cannot be inside the element 'label'.",
            ]);
        });

        it('shows at most 50 fields, and the waiting one when a place is free', () => {
            const frame = createTestRenderer();

            for (let nodeId = 1; nodeId <= 51; nodeId++) {
                frame.drawElement('filefield', {fileField: describeFileField()}, nodeId);
            }

            const countFields = () => frame.root.querySelectorAll('input').length;

            expect(countFields()).toBe(50);
            expect(frame.getBudgets()).toEqual([]);
            expect(frame.getErrors()).toHaveLength(1);

            frame.draw([['attributes', 1, {fileField: describeFileField({hasValue: true})}]]);

            expect(countFields()).toBe(50);

            frame.draw([['remove', 1]]);

            expect(countFields()).toBe(50);
            expect(frame.root.lastElementChild!.querySelector('input')).not.toBeNull();
            expect(frame.getErrors()).toHaveLength(1);

            frame.draw([['remove', 2]]);

            expect(countFields()).toBe(49);
        });

        it('counts its text as text of the app', () => {
            const frame = createTestRenderer();

            const texts = Array.from({length: 99}, (_, index) => [
                ['create', index + 1, 'p'],
                ['attributes', index + 1, {title: 'a'.repeat(5000)}],
            ]).flat();

            frame.draw(texts);

            expect(frame.getBudgets()).toEqual([]);

            for (const nodeId of [200, 201]) {
                frame.drawElement('filefield', {fileField: describeFileField({labelText: 'a'.repeat(4500)})}, nodeId);
            }

            expect(frame.getBudgets()).toEqual(['text']);
        });
    });

    describe('choosing', () => {
        it('hands the file to the viewer and tells the worker at the same moment', () => {
            const {choose, fileEvents, fileMessages, getInput} = drawField({isPictures: true});

            const file = createFile();

            choose(file);

            expect(fileMessages).toEqual([
                {
                    column: 'photo',
                    file,
                    kind: 'chooseFile',
                    pictures: true,
                    requestId: 0,
                    tableKey: 'requests',
                    version: 1,
                },
            ]);
            expect((fileMessages[0] as {file: File}).file).toBe(file);
            expect(fileEvents).toEqual([[1, {choice: 1, name: 'cat.jpg', state: 'preparing'}]]);
            expect(getInput().files).toHaveLength(0);
        });

        it('shows that it is getting ready before the viewer has answered', () => {
            const {answer, choose, getText} = drawField({hasValue: true});

            choose(createFile());

            expect(getText()).toBe('Getting ready\u2026');

            answer({kind: 'fileProgress', percent: 0, state: 'preparing'});

            expect(getText()).toBe('Getting ready\u2026');
        });

        it('does nothing without a file, with two files or by an event that no person caused', () => {
            const {choose, fileEvents, fileMessages, getText} = drawField();

            choose();
            choose(createFile('a'), createFile('b'));

            vi.mocked(isPersonEvent).mockReturnValue(false);

            choose(createFile());

            expect(fileEvents).toEqual([]);
            expect(fileMessages).toEqual([]);
            expect(getText()).toBe('Choose a file');
        });

        it.each(['its description', 'a block around it'])('drops a file when %s was disabled meanwhile', (place) => {
            const {choose, container, describe, draw, fileEvents, fileMessages, getInput} = drawField();

            if (place === 'its description') {
                describe({isDisabled: true});
            } else {
                draw([
                    ['create', 2, 'fieldset'],
                    ['attributes', 2, {disabled: true}],
                    ['append', 0, 2],
                    ['append', 2, 1],
                ]);
            }

            choose(createFile());

            expect(container).toHaveTextContent('Choose a file');
            expect(getInput().files).toHaveLength(0);
            expect(fileEvents).toEqual([]);
            expect(fileMessages).toEqual([]);
        });

        it('keeps no file in an input that has no description any more', () => {
            const {describe, fileMessages, getInput} = drawField();

            const input = getInput();

            describe({multiple: true});

            choice.choose(input, createFile());

            expect(input.files).toHaveLength(0);
            expect(fileMessages).toEqual([]);
        });

        it('shows the percentage, tells the worker only of the change, and gives the upload back', () => {
            const {answer, choose, getDetails, getText} = drawField();

            choose(createFile());

            answer({kind: 'fileProgress', percent: 0, state: 'preparing'});
            answer({kind: 'fileProgress', percent: 0, state: 'sending'});

            expect(getText()).toBe('Uploading 0%');

            answer({kind: 'fileProgress', percent: 40, state: 'sending'});

            expect(getText()).toBe('Uploading 40%');

            answer({kind: 'fileProgress', percent: 0, state: 'sending'});

            expect(getText()).toBe('Uploading 0%');

            answer({kind: 'fileUploaded', upload: UPLOAD});

            expect(getText()).toBe('Choose a file');
            expect(getDetails()).toEqual([
                {choice: 1, name: 'cat.jpg', state: 'preparing'},
                {choice: 1, name: 'cat.jpg', state: 'sending'},
                {state: 'uploaded', upload: UPLOAD},
            ]);
        });

        it('cancels the earlier file for a new one and ignores its late answer', () => {
            const {answer, choose, fileMessages, getDetails, getText} = drawField();

            choose(createFile('first'));
            choose(createFile('second'));

            expect(fileMessages.map(({kind, requestId}) => [kind, requestId])).toEqual([
                ['chooseFile', 0],
                ['cancelFile', 0],
                ['chooseFile', 1],
            ]);

            answer({kind: 'fileUploaded', upload: UPLOAD}, 0);

            expect(getText()).toBe('Getting ready\u2026');
            expect(getDetails()).toEqual([
                {choice: 1, name: 'first', state: 'preparing'},
                {choice: 2, name: 'second', state: 'preparing'},
            ]);
        });

        it('keeps the answers of two fields apart', () => {
            const frame = drawField();

            const secondContainer = frame.drawElement(
                'filefield',
                {fileField: describeFileField({column: 'scan', labelText: 'Scan'})},
                2
            );

            frame.choose(createFile('photo'));

            choice.choose(secondContainer.querySelector('input')!, createFile('scan'));

            frame.answer({kind: 'fileUploaded', upload: UPLOAD}, 1);

            expect(frame.fileEvents.at(-1)).toEqual([2, {state: 'uploaded', upload: UPLOAD}]);
            expect(frame.getText()).toBe('Getting ready\u2026');
        });

        it('keeps the upload when it is moved and ends it when it is removed', () => {
            const {answer, choose, container, draw, fileMessages, getDetails, root} = drawField();

            choose(createFile());

            draw([
                ['create', 2, 'div'],
                ['append', 0, 2],
                ['append', 2, 1],
            ]);

            answer({kind: 'fileProgress', percent: 5, state: 'sending'});

            expect(container.parentElement).toBe(root.lastElementChild);
            expect(container.parentElement).not.toBe(root);
            expect(fileMessages).toHaveLength(1);
            expect(getDetails()).toHaveLength(2);

            draw([['remove', 2]]);

            answer({kind: 'fileUploaded', upload: UPLOAD}, 0);

            expect(fileMessages.slice(1)).toEqual([{kind: 'cancelFile', requestId: 0, version: 1}]);
            expect(getDetails()).toHaveLength(2);
        });

        it('ends the upload and takes no file once the app has ended', () => {
            const {choose, fileEvents, fileMessages, renderer} = drawField();

            choose(createFile());

            renderer.end();

            expect(fileMessages.slice(1)).toEqual([{kind: 'cancelFile', requestId: 0, version: 1}]);

            choose(createFile());

            expect(fileMessages).toHaveLength(2);
            expect(fileEvents).toHaveLength(1);
        });

        it('sends nothing from an input that is no longer on the page', () => {
            const {draw, fileMessages, getInput} = drawField();

            const input = getInput();

            draw([['remove', 1]]);

            choice.choose(input, createFile());

            expect(fileMessages).toEqual([]);
        });
    });

    describe('failures', () => {
        it('tells the worker of a failure and offers the choice again', () => {
            const {choose, fail, getDetails, getText} = drawField({hasValue: true});

            choose(createFile());
            fail(false, 'The file is empty');

            expect(getText()).toBe('Choose another file');
            expect(getDetails().at(-1)).toEqual({canRetry: false, message: 'The file is empty', state: 'failed'});
        });

        it('sends the same file again to the first table and column', () => {
            const {choose, describe, fail, fileMessages, getDetails, getText} = drawField();

            const file = createFile();

            choose(file);
            fail(true);

            describe({attempt: 1, column: 'other', isPictures: true, tableKey: 'elsewhere'});

            expect(fileMessages[1]).toEqual({...fileMessages[0], requestId: 1});
            expect((fileMessages[1] as {file: File}).file).toBe(file);
            expect(getText()).toBe('Getting ready\u2026');
            expect(getDetails().at(-1)).toEqual({choice: 1, name: 'cat.jpg', state: 'preparing'});
        });

        it('does nothing by a lower or equal number, before a failure or after one that is final', () => {
            const {answer, choose, describe, fail, fileMessages} = drawField({attempt: 3});

            describe({attempt: 4});

            choose(createFile());

            describe({attempt: 5});

            fail(true);

            describe({attempt: 5, hasValue: true});
            describe({attempt: 2});

            expect(fileMessages).toHaveLength(1);

            describe({attempt: 6});

            expect(fileMessages).toHaveLength(2);

            fail(false);

            describe({attempt: 7});

            choose(createFile());

            answer({kind: 'fileUploaded', upload: UPLOAD});

            describe({attempt: 8});

            expect(fileMessages).toHaveLength(3);
        });

        it('lets the file go after five attempts', () => {
            const {choose, describe, fail, fileMessages, getDetails} = drawField();

            choose(createFile());
            fail(true);

            for (let attempt = 1; attempt <= 5; attempt++) {
                expect(getDetails().at(-1)).toMatchObject({canRetry: true});

                describe({attempt});
                fail(true);
            }

            expect(getDetails().at(-1)).toEqual({canRetry: false, message: 'Broken', state: 'failed'});

            describe({attempt: 6});

            expect(fileMessages).toHaveLength(6);

            choose(createFile());
            fail(true);

            expect(getDetails().at(-1)).toMatchObject({canRetry: true});
        });

        it.each(['preparing', 'sending', 'failed'])('cancels while it is %s', (state) => {
            const {answer, choose, describe, fail, fileMessages, getDetails, getText} = drawField();

            choose(createFile());

            describe({isDisabled: true});

            if (state === 'sending') {
                answer({kind: 'fileProgress', percent: 5, state: 'sending'});
            } else if (state === 'failed') {
                fail(true);
            }

            describe({canceled: 1, isDisabled: true});

            expect(getText()).toBe('Choose a file');
            expect(getDetails().at(-1)).toEqual({state: 'canceled'});
            expect(fileMessages.filter(({kind}) => kind === 'cancelFile')).toHaveLength(state === 'failed' ? 0 : 1);

            const {length} = fileMessages;

            describe({attempt: 1, canceled: 1});
            describe({attempt: 1, canceled: 2});

            expect(fileMessages).toHaveLength(length);
            expect(getDetails().filter((detail) => detail.state === 'canceled')).toHaveLength(2);
        });

        it('answers a second try that comes too late, so that the worker does not wait', () => {
            const {answer, choose, describe, fail, fileMessages, getDetails} = drawField({attempt: 1});

            expect(getDetails()).toEqual([]);

            describe({attempt: 2});

            expect(getDetails()).toEqual([{state: 'canceled'}]);

            choose(createFile());

            const {length} = getDetails();

            describe({attempt: 3});

            expect(getDetails()).toHaveLength(length);

            fail(false, 'The file is empty');

            describe({attempt: 4});

            const failure = {canRetry: false, message: 'The file is empty', state: 'failed'};

            expect(getDetails().slice(length)).toEqual([failure, failure]);

            choose(createFile());
            answer({kind: 'fileUploaded', upload: UPLOAD});

            describe({attempt: 5});
            describe({attempt: 5, hasValue: true});

            expect(getDetails().slice(-2)).toEqual([{state: 'uploaded', upload: UPLOAD}, {state: 'canceled'}]);
            expect(fileMessages).toHaveLength(2);
        });

        it('answers a second try that rose while the field had no valid description', () => {
            const {choose, describe, fail, getDetails} = drawField();

            choose(createFile());
            fail(true);

            describe({attempt: -1});

            expect(getDetails().at(-1)).toEqual({state: 'canceled'});

            const {length} = getDetails();

            describe({attempt: 1});

            expect(getDetails().slice(length)).toEqual([{state: 'canceled'}]);
        });

        it('ends only the choice that the description names', () => {
            const {answer, choose, describe, fail, fileMessages, getDetails, getText} = drawField();

            choose(createFile());
            fail(true);

            choose(createFile('dog.jpg'));

            expect(getDetails().at(-1)).toEqual({choice: 2, name: 'dog.jpg', state: 'preparing'});

            describe({canceled: 1});

            expect(getText()).toBe('Getting ready\u2026');
            expect(fileMessages.map(({kind}) => kind)).toEqual(['chooseFile', 'chooseFile']);

            answer({kind: 'fileProgress', percent: 5, state: 'sending'});

            describe({canceled: 2});

            expect(getText()).toBe('Choose a file');
            expect(fileMessages.at(-1)!.kind).toBe('cancelFile');
            expect(getDetails().slice(-2)).toEqual([
                {choice: 2, name: 'dog.jpg', state: 'sending'},
                {state: 'canceled'},
            ]);
        });

        it('cancels when both numbers rise', () => {
            const {choose, describe, fail, fileMessages, getDetails} = drawField();

            choose(createFile());
            fail(true);

            describe({attempt: 1, canceled: 1});

            expect(fileMessages).toHaveLength(1);
            expect(getDetails().at(-1)).toEqual({state: 'canceled'});
        });
    });

    describe('in a form', () => {
        it('holds the form while the file is not there', () => {
            const {answer, choose, describe, fail, getInput} = drawField({hasValue: true});

            const getMessage = () => getInput().validationMessage;

            expect(getMessage()).toBe('');

            choose(createFile());

            expect(getMessage()).toBe(BUSY_MESSAGE);

            answer({kind: 'fileProgress', percent: 5, state: 'sending'});

            expect(getMessage()).toBe(BUSY_MESSAGE);

            fail(true);

            expect(getMessage()).toBe(FAILED_MESSAGE);

            describe({hasValue: true, labelText: 'Scan'});

            expect(getMessage()).toBe(FAILED_MESSAGE.replace('Photo', 'Scan'));

            choose(createFile());

            describe({hasValue: true});

            expect(getMessage()).toBe(BUSY_MESSAGE);

            answer({kind: 'fileUploaded', upload: UPLOAD});

            expect(getMessage()).toBe('');

            choose(createFile());
            fail(false);

            expect(getMessage()).toBe(FINAL_MESSAGE);

            describe({canceled: 3, hasValue: true});

            expect(getMessage()).toBe('');
        });

        it('is cleared together with the value', () => {
            const {choose, describe, fail, getInput} = drawField({hasValue: true, required: true});

            choose(createFile());
            fail(true);

            describe({canceled: 1, hasValue: false});

            expect(getInput().validity.customError).toBe(false);
            expect(getInput().validity.valueMissing).toBe(true);
        });
    });
});
