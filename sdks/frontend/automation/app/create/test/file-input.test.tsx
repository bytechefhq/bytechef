// @vitest-environment jsdom
import {
    act,
    type FormEvent,
    Fragment,
    type MouseEvent,
    type ReactNode,
    StrictMode,
    useLayoutEffect,
    useState,
} from 'react';
import {createPortal} from 'react-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {SERVICE_FAILED_MESSAGE} from '../../library/src/files/fileTexts';
import {FileInput, type FileInputProps} from '../template/src/components/files/file-input';
import {FileError, uploadFile} from './fake-files';
import {
    chooseFile,
    click,
    getButton,
    getDescription,
    getName,
    putFiles,
    removeAll,
    render,
    renderOnServer,
} from './render';

type UploadOptionsType = Parameters<typeof uploadFile>[0];

type UploadType = Awaited<ReturnType<typeof uploadFile>>;

interface StartedUploadI extends UploadOptionsType {
    fail: (error: Error) => Promise<void>;
    finish: (upload?: UploadType) => Promise<void>;
    progress: (state: 'preparing' | 'sending', percent: number) => Promise<void>;
}

const BUSY_MESSAGE = 'Wait until the file for "Photo" is uploaded.';
const FAILED_MESSAGE = 'The file for "Photo" was not uploaded. Try again, or click Cancel to save without it.';
const FINAL_MESSAGE = 'The file for "Photo" was not uploaded. Choose another one, or click Cancel to save without it.';
const NOT_RECEIVED_MESSAGE = 'The file was not received completely. Please try again.';
const SIGN_IN_MESSAGE = 'You are not signed in. Sign in, then try again.';

const STOPPED_MESSAGE =
    'The upload of "cat.jpg" was stopped because the form changed. Choose the file again if you still need it.';

const TOO_LARGE_TO_SHOW = 'This picture is too large to be shown. It can only be saved as a file.';

const ROW_FILE = {id: 9, isPicture: true, name: 'old.png', size: 2_621_440, type: 'image/png'};
const OTHER_ROW_FILE = {...ROW_FILE, id: 10, name: 'other.png'};
const UPLOAD = {isPicture: true, name: 'cat.jpg', size: 5, type: 'image/jpeg', uploadId: 'upload-1'};

const notReceived = () => new FileError(NOT_RECEIVED_MESSAGE, {canRetry: true, code: 'APP_FILE_NOT_RECEIVED'});

const notSignedIn = () => new FileError(SIGN_IN_MESSAGE, {canRetry: true, needsSignIn: true});

describe('FileInput', () => {
    let uploads: StartedUploadI[] = [];

    beforeEach(() => {
        uploads = [];

        uploadFile.mockReset();

        uploadFile.mockImplementation(
            (options) =>
                new Promise((resolve, reject) => {
                    uploads.push({
                        ...options,
                        fail: (error) => act(async () => reject(error)),
                        finish: (upload = UPLOAD) => act(async () => resolve(upload)),
                        progress: (state, percent) => act(async () => options.onProgress?.(state, percent)),
                    });
                })
        );
    });

    afterEach(removeAll);

    const startField = async (initialProps: Partial<FileInputProps> = {}) => {
        const onBusyChange = vi.fn();
        const onChange = vi.fn();
        const onSubmit = vi.fn((event: FormEvent) => event.preventDefault());

        let props: FileInputProps = {
            column: 'photo',
            label: 'Photo',
            onBusyChange,
            onChange,
            tableKey: 'requests',
            value: null,
            ...initialProps,
        };

        const createForm = () => (
            <form onSubmit={onSubmit}>
                <FileInput {...props} />

                <button type="submit">Save</button>
            </form>
        );

        const {container, show} = await render(createForm());

        const getInput = () => container.querySelector('input')!;

        return {
            change: (changes: Partial<FileInputProps>) => {
                props = {...props, ...changes};

                return show(createForm());
            },
            choose: (name = 'cat.jpg') => chooseFile(getInput(), new File(['bytes'], name)),
            getAlert: () => container.querySelector('[role=alert]')?.textContent,
            getGroup: () => container.querySelector('fieldset')!,
            getInput,
            getLink: () => container.querySelector('a'),
            getStatus: () => container.querySelector('[role=status]')!.textContent,
            onBusyChange,
            onChange,
            onSubmit,
            show,
            submit: () => click(getButton('Save')!),
        };
    };

    describe('field', () => {
        it('is a group with a name, and ties hint, error and status to the input', async () => {
            const {getAlert, getGroup, getInput} = await startField({
                error: 'Missing',
                hint: 'Up to 10 MB',
                pictures: true,
                value: ROW_FILE,
            });

            const legend = getGroup().querySelector('legend')!;

            expect(legend.textContent).toBe('Photo');
            expect(getName(getInput())).toBe('Photo Choose another file');
            expect(getDescription(getInput())).toBe('old.png, 2.5 MB Up to 10 MB Missing');
            expect(getInput().getAttribute('aria-invalid')).toBe('true');
            expect(getAlert()).toBe('Missing');
        });

        it('takes any file, or the three kinds of pictures, and never asks for the camera only', async () => {
            const {change, getInput} = await startField();

            expect(getInput().type).toBe('file');
            expect(getInput().hasAttribute('accept')).toBe(false);
            expect(getInput().multiple).toBe(false);
            expect(getName(getInput())).toBe('Photo Choose a file');

            await change({pictures: true});

            expect(getInput().accept).toBe('image/jpeg,image/png,image/webp');
            expect(getInput().hasAttribute('capture')).toBe(false);
            expect(getName(getInput())).toBe('Photo Choose a picture');
        });

        it('asks for a file only when it is required and empty', async () => {
            const {change, getInput, onSubmit, submit} = await startField({required: true});

            expect(getInput().required).toBe(true);
            expect(getInput().hasAttribute('aria-invalid')).toBe(false);

            await submit();

            expect(onSubmit).not.toHaveBeenCalled();

            await change({value: ROW_FILE});

            expect(getInput().required).toBe(false);

            await submit();

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });

        it.each([
            [900, '900 B'],
            [1024, '1.0 KB'],
            [81_234, '79 KB'],
            [10_485_760, '10 MB'],
        ])('shows a size of %i bytes as %s', async (size, text) => {
            const {getStatus} = await startField({value: {...ROW_FILE, size}});

            expect(getStatus()).toBe(`old.png, ${text}`);
        });

        it.each([
            ['a stored picture that cannot be shown', {...ROW_FILE, isPicture: false}, true, true],
            ['a picture', ROW_FILE, true, false],
            ['another file', {...ROW_FILE, isPicture: false, type: 'application/pdf'}, true, false],
            ['a field for any file', {...ROW_FILE, isPicture: false}, false, false],
        ])('says that a picture is too large to be shown only for %s', async (_, value, pictures, isShown) => {
            const {getInput} = await startField({pictures, value});

            expect(getDescription(getInput()).includes(TOO_LARGE_TO_SHOW)).toBe(isShown);
        });

        it('names the column in its texts when the label is no text', async () => {
            const {choose, getInput} = await startField({label: <b>Photo</b>});

            await choose();

            expect(getInput().validationMessage).toBe('Wait until the file for "photo" is uploaded.');
        });

        it.each([
            ['a number', 2027, '2027'],
            ['spaces', ' Photo \n of  the   desk ', 'Photo of the desk'],
            ['only spaces', '  ', 'photo'],
            ['a long text', 'x'.repeat(300), 'x'.repeat(200)],
            ['a long text with a broken end', `${'x'.repeat(199)}\u{1f4f7}`, 'x'.repeat(199)],
        ])('names itself in its texts after a label with %s', async (_, label, name) => {
            const {choose, getInput} = await startField({label});

            await choose();

            expect(getInput().validationMessage).toBe(`Wait until the file for "${name}" is uploaded.`);
        });

        it('keeps the direction of a name from changing the text around it', async () => {
            await startField({value: {...ROW_FILE, name: 'photo\u202egnp.exe'}});

            expect(document.querySelector('[dir=auto]')!.textContent).toBe('photo\u202egnp.exe');
        });
    });

    describe('upload', () => {
        it('starts at once, shows name and percent and gives the whole answer', async () => {
            const {change, choose, getInput, getStatus, onChange} = await startField({pictures: true, value: ROW_FILE});

            const file = new File(['bytes'], 'cat.jpg');

            await chooseFile(getInput(), file);

            expect(uploads).toEqual([
                expect.objectContaining({column: 'photo', file, pictures: true, tableKey: 'requests'}),
            ]);
            expect(getInput().files).toHaveLength(0);
            expect(getStatus()).toBe('Uploading cat.jpg');
            expect(getName(getInput())).toBe('Photo Getting ready\u2026');

            await uploads[0]!.progress('sending', 40);

            expect(getName(getInput())).toBe('Photo Uploading 40%');
            expect(getStatus()).toBe('Uploading cat.jpg');
            expect(onChange).not.toHaveBeenCalled();

            await uploads[0]!.finish();

            expect(onChange.mock.calls).toEqual([[UPLOAD]]);

            await change({value: UPLOAD});

            expect(getStatus()).toBe('cat.jpg, 5 B');
            expect(getButton('Cancel')).toBeUndefined();
            expect(getName(getInput())).toBe('Photo Choose another file');

            await choose('dog.jpg');

            expect(uploads).toHaveLength(2);
        });

        it('does nothing when the person closes the choice without a file', async () => {
            const {getInput, getStatus} = await startField();

            await chooseFile(getInput());

            expect(uploads).toHaveLength(0);
            expect(getStatus()).toBe('');
        });

        it('takes none of several dropped files', async () => {
            const {getInput, getStatus} = await startField();

            await chooseFile(getInput(), new File(['a'], 'cat.jpg'), new File(['b'], 'dog.jpg'));

            expect(uploads).toHaveLength(0);
            expect(getStatus()).toBe('');
            expect(getInput().files).toHaveLength(0);
        });

        it('keeps a dialog around it open when the person closes the choice', async () => {
            const onCancel = vi.fn();
            const onNativeCancel = vi.fn();

            const {container} = await render(
                <dialog onCancel={onCancel} open>
                    <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={null} />
                </dialog>
            );

            container.addEventListener('cancel', onNativeCancel);

            await act(async () => {
                container.querySelector('input')!.dispatchEvent(new Event('cancel', {bubbles: true}));
            });

            expect(onCancel).not.toHaveBeenCalled();
            expect(onNativeCancel).not.toHaveBeenCalled();
        });

        it('shows the common text for an error that is not meant for people', async () => {
            const {choose, getAlert, getLink} = await startField();

            await choose();
            await uploads[0]!.fail(new TypeError('x is not a function'));

            expect(getAlert()).toBe(SERVICE_FAILED_MESSAGE);
            expect(getLink()).toBeNull();

            await click(getButton('Try again')!);

            expect(uploads).toHaveLength(2);
        });

        it('calls the handlers of the last render', async () => {
            const {change, choose, onBusyChange, onChange} = await startField();

            const onLaterBusyChange = vi.fn();
            const onLaterChange = vi.fn();

            await choose();
            await change({onBusyChange: onLaterBusyChange, onChange: onLaterChange});
            await uploads[0]!.finish();

            expect(onBusyChange.mock.calls).toEqual([[true]]);
            expect(onLaterBusyChange.mock.calls).toEqual([[false]]);
            expect(onChange).not.toHaveBeenCalled();
            expect(onLaterChange.mock.calls).toEqual([[UPLOAD]]);
        });

        it('keeps the form from being sent while a file is on its way and says why', async () => {
            const {choose, getInput, onBusyChange, onSubmit, submit} = await startField();

            expect(onBusyChange).not.toHaveBeenCalled();

            await choose();

            expect(getInput().validationMessage).toBe(BUSY_MESSAGE);
            expect(getDescription(getInput())).toBe(`Uploading cat.jpg ${BUSY_MESSAGE}`);
            expect(onBusyChange.mock.calls).toEqual([[true]]);

            await submit();

            expect(onSubmit).not.toHaveBeenCalled();

            await uploads[0]!.progress('sending', 40);
            await uploads[0]!.finish();

            expect(getInput().validationMessage).toBe('');
            expect(onBusyChange.mock.calls).toEqual([[true], [false]]);

            await submit();

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });

        it('keeps the form from being sent after a failure, and Try again sends the same file', async () => {
            const {choose, getAlert, getInput, getStatus, onBusyChange, onChange, onSubmit, submit} =
                await startField();

            await choose();
            await uploads[0]!.progress('sending', 40);
            await uploads[0]!.fail(notReceived());

            expect(getAlert()).toBe(NOT_RECEIVED_MESSAGE);
            expect(getStatus()).toBe('');
            expect(getName(getInput())).toBe('Photo Choose a file');
            expect(getInput().validationMessage).toBe(FAILED_MESSAGE);
            expect(getDescription(getInput())).toBe(`${NOT_RECEIVED_MESSAGE} ${FAILED_MESSAGE}`);
            expect(onBusyChange.mock.calls).toEqual([[true]]);

            await submit();

            expect(onSubmit).not.toHaveBeenCalled();

            await click(getButton('Try again')!);

            expect(uploads).toHaveLength(2);
            expect(uploads[1]!.file).toBe(uploads[0]!.file);
            expect(getAlert()).toBeUndefined();
            expect(getButton('Try again')).toBeUndefined();
            expect(getStatus()).toBe('Uploading cat.jpg');
            expect(getName(getInput())).toBe('Photo Getting ready\u2026');
            expect(document.activeElement).toBe(getInput());

            await uploads[1]!.finish();

            expect(onChange.mock.calls).toEqual([[UPLOAD]]);
            expect(onBusyChange.mock.calls).toEqual([[true], [false]]);
        });

        it('offers no second try when it does not help', async () => {
            const {choose, getAlert, getInput} = await startField();

            await choose();
            await uploads[0]!.fail(new FileError('The file is empty'));

            expect(getAlert()).toBe('The file is empty');
            expect(getInput().validationMessage).toBe(FINAL_MESSAGE);
            expect(getButton('Try again')).toBeUndefined();
            expect(getButton('Cancel')).toBeDefined();
        });

        it('offers five more tries, and five for the next file', async () => {
            const {choose, getInput} = await startField();

            for (const name of ['cat.jpg', 'dog.jpg']) {
                await choose(name);

                for (let attempt = 0; attempt < 5; attempt++) {
                    await uploads.at(-1)!.fail(notReceived());
                    await click(getButton('Try again')!);
                }

                await uploads.at(-1)!.fail(notReceived());

                expect(getButton('Try again')).toBeUndefined();
                expect(getInput().validationMessage).toBe(FINAL_MESSAGE);
            }

            expect(uploads).toHaveLength(12);
        });

        it.each(['busy', 'failed'])('Cancel keeps the old value while it is %s', async (state) => {
            const {choose, getInput, getStatus, onBusyChange, onChange} = await startField({value: ROW_FILE});

            await choose();

            if (state === 'failed') {
                await uploads[0]!.fail(notReceived());
            }

            await click(getButton('Cancel')!);

            expect(uploads[0]!.signal!.aborted).toBe(true);
            expect(document.activeElement).toBe(getInput());
            expect(getInput().validationMessage).toBe('');
            expect(getStatus()).toBe('old.png, 2.5 MB');
            expect(getButton('Cancel')).toBeUndefined();
            expect(onChange).not.toHaveBeenCalled();
            expect(onBusyChange).toHaveBeenLastCalledWith(false);
        });

        it.each(['idle', 'busy', 'failed'])('Remove gives null while it is %s', async (state) => {
            const {change, choose, getInput, getStatus, onChange} = await startField({value: ROW_FILE});

            if (state !== 'idle') {
                await choose();
            }

            if (state === 'failed') {
                await uploads[0]!.fail(notReceived());
            }

            await click(getButton('Remove')!);

            expect(onChange.mock.calls).toEqual([[null]]);
            expect(document.activeElement).toBe(getInput());

            await change({value: null});

            expect(getStatus()).toBe('');
            expect(getButton('Remove')).toBeUndefined();
            expect(getButton('Cancel')).toBeUndefined();
            expect(uploads.every(({signal}) => signal!.aborted)).toBe(true);
        });

        it.each([
            ['Cancel', 'finish', ''],
            ['Cancel', 'fail', ''],
            ['another choice', 'finish', 'Uploading dog.jpg'],
            ['another choice', 'fail', 'Uploading dog.jpg'],
        ] as const)('after %s a late answer changes nothing: %s', async (end, answer, status) => {
            const {choose, getAlert, getInput, getStatus, onChange} = await startField();

            await choose();
            await (end === 'Cancel' ? click(getButton('Cancel')!) : choose('dog.jpg'));

            const name = getName(getInput());

            expect(uploads[0]!.signal!.aborted).toBe(true);

            await uploads[0]!.progress('sending', 100);
            await (answer === 'finish' ? uploads[0]!.finish() : uploads[0]!.fail(notReceived()));

            expect(onChange).not.toHaveBeenCalled();
            expect(getAlert()).toBeUndefined();
            expect(getName(getInput())).toBe(name);
            expect(getStatus()).toBe(status);
        });

        it('ends the upload when the person leaves the page', async () => {
            const {choose, onBusyChange, onChange, show} = await startField();

            await choose();
            await show(null);

            expect(uploads[0]!.signal!.aborted).toBe(true);
            expect(onBusyChange.mock.calls).toEqual([[true], [false]]);

            await uploads[0]!.finish();

            expect(onChange).not.toHaveBeenCalled();
        });

        it('gives the focus to the field when Cancel goes away under it, and only then', async () => {
            const {choose, getInput} = await startField();

            await choose();

            getButton('Save')!.focus();

            await uploads[0]!.finish();

            expect(document.activeElement).toBe(getButton('Save'));

            await choose();

            getButton('Cancel')!.focus();

            await uploads[1]!.finish();

            expect(document.activeElement).toBe(getInput());
        });

        it('neither sends the form nor reaches the parts around it with its buttons', async () => {
            const onClick = vi.fn();
            const onFormChange = vi.fn();
            const onKeyDown = vi.fn();
            const onSubmit = vi.fn((event: FormEvent) => event.preventDefault());

            const {container} = await render(
                <form onChange={onFormChange} onClick={onClick} onKeyDown={onKeyDown} onSubmit={onSubmit}>
                    <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={ROW_FILE} />
                </form>
            );

            await chooseFile(container.querySelector('input')!, new File(['bytes'], 'cat.jpg'));
            await uploads[0]!.fail(notReceived());

            const pressEnter = (element: HTMLElement) =>
                act(async () => {
                    element.dispatchEvent(new KeyboardEvent('keydown', {bubbles: true, key: 'Enter'}));
                });

            await pressEnter(container.querySelector('input')!);

            for (const name of ['Try again', 'Cancel', 'Remove']) {
                const button = getButton(name)!;

                await pressEnter(button);

                expect(button.type).toBe('button');

                await click(button);
            }

            for (const handler of [onClick, onFormChange, onKeyDown, onSubmit]) {
                expect(handler).not.toHaveBeenCalled();
            }
        });

        it('works in strict mode', async () => {
            const onChange = vi.fn();

            const {container} = await render(
                <StrictMode>
                    <FileInput column="photo" label="Photo" onChange={onChange} tableKey="requests" value={null} />
                </StrictMode>
            );

            await chooseFile(container.querySelector('input')!, new File(['bytes'], 'cat.jpg'));

            expect(uploads).toHaveLength(1);

            await uploads[0]!.finish();

            expect(onChange.mock.calls).toEqual([[UPLOAD]]);
        });
    });

    describe('before the page is ready', () => {
        const startOnServer = async (
            props: Partial<FileInputProps>,
            Wrapper: typeof Fragment | typeof StrictMode = Fragment,
            ...files: File[]
        ) => {
            const onChange = vi.fn();

            const {container, hydrate} = renderOnServer(
                <Wrapper>
                    <FileInput
                        column="photo"
                        label="Photo"
                        onChange={onChange}
                        tableKey="requests"
                        value={null}
                        {...props}
                    />
                </Wrapper>
            );

            const input = container.querySelector('input')!;

            putFiles(input, ...files);

            await hydrate();

            expect(container.querySelector('input')).toBe(input);

            return {input, onChange};
        };

        it.each([
            ['once', Fragment],
            ['once in strict mode', StrictMode],
        ])('sends a file that was chosen early %s', async (_, Wrapper) => {
            const file = new File(['bytes'], 'cat.jpg');

            const {input, onChange} = await startOnServer({}, Wrapper, file);

            expect(uploads).toEqual([expect.objectContaining({column: 'photo', file, tableKey: 'requests'})]);
            expect(uploads[0]!.signal!.aborted).toBe(false);
            expect(input.files).toHaveLength(0);
            expect(input.validationMessage).toBe(BUSY_MESSAGE);

            await uploads[0]!.finish();

            expect(onChange.mock.calls).toEqual([[UPLOAD]]);
        });

        it.each([
            ['a field with a value', {value: ROW_FILE}, 1],
            ['a disabled field', {disabled: true}, 1],
            ['several files', {}, 2],
        ])('clears the input of %s', async (_, props, count) => {
            const files = Array.from({length: count}, () => new File(['bytes'], 'cat.jpg'));

            const {input} = await startOnServer(props, StrictMode, ...files);

            expect(uploads).toHaveLength(0);
            expect(input.files).toHaveLength(0);
        });

        it('sends nothing when the saved file comes with the first drawing', async () => {
            function Page() {
                const [value, setValue] = useState<FileInputProps['value']>(null);

                useLayoutEffect(() => setValue(ROW_FILE), []);

                return <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={value} />;
            }

            const {container, hydrate} = renderOnServer(<Page />);

            const input = container.querySelector('input')!;

            putFiles(input, new File(['bytes'], 'cat.jpg'));

            await hydrate();

            expect(uploads).toHaveLength(0);
            expect(input.files).toHaveLength(0);
            expect(container.querySelector('[role=status]')!.textContent).toBe('old.png, 2.5 MB');
        });
    });

    describe('held form', () => {
        const startForm = async (createPage: (field: ReactNode, onSubmit: () => void) => ReactNode, props = {}) => {
            const onSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());

            const field = (
                <FileInput
                    column="photo"
                    label="Photo"
                    onChange={vi.fn()}
                    tableKey="requests"
                    value={null}
                    {...props}
                />
            );

            const {show} = await render(createPage(field, onSubmit));

            const getInput = () => document.querySelector('input')!;

            return {
                choose: () => chooseFile(getInput(), new File(['bytes'], 'cat.jpg')),
                getInput,
                onSubmit,
                remove: () => show(createPage(null, onSubmit)),
                submit: () => click(getButton('Save')!),
            };
        };

        const createFreeForm = (field: ReactNode, onSubmit: () => void) => (
            <form noValidate onSubmit={onSubmit}>
                {field}
                <button>Save</button>
            </form>
        );

        const pages: [name: string, createPage: (field: ReactNode, onSubmit: () => void) => ReactNode][] = [
            ['a form that is not validated', createFreeForm],
            [
                'a form in a dialog',
                (field, onSubmit) => (
                    <dialog open>
                        <form noValidate onSubmit={onSubmit}>
                            {field}
                            <button>Save</button>
                        </form>
                    </dialog>
                ),
            ],
            [
                'a form in a portal',
                (field, onSubmit) => (
                    <div onSubmit={onSubmit}>{createPortal(createFreeForm(field, onSubmit), document.body)}</div>
                ),
            ],
            [
                'a form that listens early',
                (field, onSubmit) => (
                    <div onSubmitCapture={onSubmit}>
                        <form noValidate onSubmitCapture={onSubmit}>
                            {field}
                            <button>Save</button>
                        </form>
                    </div>
                ),
            ],
            [
                'a form with an action',
                (field, onSubmit) => (
                    <form action={onSubmit} noValidate>
                        {field}
                        <button>Save</button>
                    </form>
                ),
            ],
        ];

        it.each(pages)('is not sent from %s', async (_, createPage) => {
            const {choose, getInput, onSubmit, submit} = await startForm(createPage);

            await choose();
            await submit();

            expect(document.activeElement).toBe(getInput());

            await uploads[0]!.fail(notReceived());

            getButton('Save')!.focus();

            await submit();

            expect(document.activeElement).toBe(getInput());
            expect(onSubmit).not.toHaveBeenCalled();
        });

        it('stops the browser and every other listener when a button skips the validation', async () => {
            const {choose, getInput, onSubmit} = await startForm((field, onFormSubmit) => (
                <form onSubmit={onFormSubmit}>
                    {field}
                    <button formNoValidate>Save</button>
                </form>
            ));

            const form = getInput().form!;
            const onNativeSubmit = vi.fn();

            form.addEventListener('submit', onNativeSubmit, true);

            await choose();

            const event = new Event('submit', {bubbles: true, cancelable: true});

            await act(async () => {
                form.dispatchEvent(event);
            });

            expect(event.defaultPrevented).toBe(true);
            expect(onNativeSubmit).not.toHaveBeenCalled();
            expect(onSubmit).not.toHaveBeenCalled();
        });

        it.each(['success', 'Cancel', 'Remove', 'leaving'])('is free again after %s', async (end) => {
            const {choose, onSubmit, remove, submit} = await startForm(
                createFreeForm,
                end === 'Remove' ? {value: ROW_FILE} : {}
            );

            await choose();

            if (end === 'success') {
                await uploads[0]!.finish();
            } else if (end === 'leaving') {
                await remove();
            } else {
                await click(getButton(end)!);
            }

            await submit();

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });

        it('shows and focuses its message when a fieldset around it is disabled', async () => {
            function Page({onSubmit}: {onSubmit: () => void}) {
                const [isDisabled, setIsDisabled] = useState(false);

                return (
                    <form noValidate onSubmit={onSubmit}>
                        <fieldset disabled={isDisabled}>
                            <FileInput
                                column="photo"
                                label="Photo"
                                onChange={vi.fn()}
                                tableKey="requests"
                                value={null}
                            />
                        </fieldset>
                        <button onClick={() => setIsDisabled(true)} type="button">
                            Disable
                        </button>
                        <button>Save</button>
                    </form>
                );
            }

            const onSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());

            await render(<Page onSubmit={onSubmit} />);
            await chooseFile(document.querySelector('input')!, new File(['bytes'], 'cat.jpg'));
            await click(getButton('Disable')!);
            await click(getButton('Save')!);

            expect(onSubmit).not.toHaveBeenCalled();
            expect(document.activeElement!.textContent).toBe(BUSY_MESSAGE);
        });

        it('follows the input to another form', async () => {
            const onFirstSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());
            const onSecondSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());

            await render(
                <>
                    <form noValidate onSubmit={onFirstSubmit}>
                        <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={null} />
                        <button>First</button>
                    </form>
                    <form id="second" noValidate onSubmit={onSecondSubmit}>
                        <button>Second</button>
                    </form>
                </>
            );

            const input = document.querySelector('input')!;

            await chooseFile(input, new File(['bytes'], 'cat.jpg'));
            await click(getButton('Second')!);

            expect(onSecondSubmit).toHaveBeenCalledTimes(1);

            input.setAttribute('form', 'second');

            await click(getButton('First')!);
            await click(getButton('Second')!);

            expect(onFirstSubmit).toHaveBeenCalledTimes(1);
            expect(onSecondSubmit).toHaveBeenCalledTimes(1);
        });

        it('lets a button of its own close a dialog, but holds a form that only closes it', async () => {
            const onSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());

            const createPage = (method: 'dialog' | 'post') => (
                <dialog open>
                    <form method={method} noValidate onSubmit={onSubmit}>
                        <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={null} />
                        <button formMethod="dialog">Close</button>
                        <button>Save</button>
                    </form>
                </dialog>
            );

            const {show} = await render(createPage('post'));

            await chooseFile(document.querySelector('input')!, new File(['bytes'], 'cat.jpg'));
            await click(getButton('Save')!);

            expect(onSubmit).not.toHaveBeenCalled();

            await click(getButton('Close')!);

            expect(onSubmit).toHaveBeenCalledTimes(1);

            await show(createPage('dialog'));
            await click(getButton('Save')!);

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });

        it('waits for both of two fields', async () => {
            const onSubmit = vi.fn((event?: FormEvent) => event?.preventDefault());

            await render(
                <form noValidate onSubmit={onSubmit}>
                    <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={null} />
                    <FileInput column="manual" label="Manual" onChange={vi.fn()} tableKey="requests" value={null} />
                    <button>Save</button>
                </form>
            );

            const [photo, manual] = document.querySelectorAll('input');

            await chooseFile(photo!, new File(['bytes'], 'cat.jpg'));
            await chooseFile(manual!, new File(['bytes'], 'manual.pdf'));
            await click(getButton('Save')!);

            expect(document.activeElement).toBe(photo);

            await uploads[0]!.finish();
            await click(getButton('Save')!);

            expect(document.activeElement).toBe(manual);
            expect(onSubmit).not.toHaveBeenCalled();

            await uploads[1]!.finish();
            await click(getButton('Save')!);

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });
    });

    describe('sign-in', () => {
        it('offers to sign in in a new tab, and Try again works afterwards', async () => {
            const {choose, getAlert, getInput, getLink, onChange} = await startField();

            await choose();

            expect(getLink()).toBeNull();

            await uploads[0]!.fail(notSignedIn());

            const link = getLink()!;

            expect(getAlert()).toBe(SIGN_IN_MESSAGE);
            expect(getInput().validationMessage).toBe(FAILED_MESSAGE);
            expect(link.textContent).toBe('Sign in');
            expect(link.getAttribute('href')).toBe('/auth/login?returnTo=/');
            expect(link.target).toBe('_blank');
            expect(link.rel).toBe('noopener');
            expect(link.hasAttribute('type')).toBe(false);

            await click(getButton('Try again')!);

            expect(getLink()).toBeNull();

            await uploads[1]!.finish();

            expect(onChange.mock.calls).toEqual([[UPLOAD]]);
        });

        it('does not reach the parts around it with the link', async () => {
            const onClick = vi.fn((event: MouseEvent) => event.preventDefault());

            const {container} = await render(
                <div onClick={onClick}>
                    <FileInput column="photo" label="Photo" onChange={vi.fn()} tableKey="requests" value={null} />
                </div>
            );

            await chooseFile(container.querySelector('input')!, new File(['bytes'], 'cat.jpg'));
            await uploads[0]!.fail(notSignedIn());

            const link = container.querySelector('a')!;

            link.removeAttribute('href');

            await click(link);

            expect(onClick).not.toHaveBeenCalled();
        });

        it('offers neither when the app has no sign-in', async () => {
            const message = "Files can't be added here, because this app has no sign-in.";

            const {choose, getAlert, getLink} = await startField();

            await choose();
            await uploads[0]!.fail(new FileError(message, {code: 'NO_SIGN_IN'}));

            expect(getAlert()).toBe(message);
            expect(getLink()).toBeNull();
            expect(getButton('Try again')).toBeUndefined();
        });
    });

    describe('value and place', () => {
        it.each(['busy', 'failed'])('ends an upload that is %s when the app shows another row', async (state) => {
            const {change, choose, getAlert, getInput, getStatus, onBusyChange, onChange} = await startField({
                value: ROW_FILE,
            });

            await choose();

            if (state === 'failed') {
                await uploads[0]!.fail(notReceived());
            }

            await change({value: OTHER_ROW_FILE});

            expect(uploads[0]!.signal!.aborted).toBe(true);
            expect(getStatus()).toBe(`other.png, 2.5 MB${STOPPED_MESSAGE}`);
            expect(getDescription(getInput())).toContain(STOPPED_MESSAGE);
            expect(getAlert()).toBeUndefined();
            expect(getButton('Cancel')).toBeUndefined();
            expect(getInput().validationMessage).toBe('');
            expect(document.activeElement).not.toBe(getInput());
            expect(onBusyChange).toHaveBeenLastCalledWith(false);

            await uploads[0]!.finish();

            expect(onChange).not.toHaveBeenCalled();
            expect(getStatus()).toContain(STOPPED_MESSAGE);

            await change({value: {...OTHER_ROW_FILE}});

            expect(getStatus()).toContain(STOPPED_MESSAGE);
        });

        it.each(['the next choice', 'Remove', 'another value'])('says that it was stopped until %s', async (end) => {
            const {change, choose, getStatus} = await startField({value: ROW_FILE});

            await choose();
            await change({value: OTHER_ROW_FILE});

            expect(getStatus()).toContain(STOPPED_MESSAGE);

            if (end === 'the next choice') {
                await choose('dog.jpg');

                expect(getStatus()).toBe('Uploading dog.jpg');
            } else if (end === 'Remove') {
                await click(getButton('Remove')!);

                expect(getStatus()).toBe('other.png, 2.5 MB');
            } else {
                await change({value: null});

                expect(getStatus()).toBe('');
            }
        });

        it('ends an upload when the app empties the field or fills an empty one', async () => {
            const {change, choose} = await startField({value: ROW_FILE});

            await choose();
            await change({value: null});

            expect(uploads[0]!.signal!.aborted).toBe(true);

            await choose();
            await change({value: ROW_FILE});

            expect(uploads[1]!.signal!.aborted).toBe(true);
        });

        it.each([
            ['a new object for the same file', {...UPLOAD}],
            ['the stored file in place of its own upload', {...UPLOAD, id: 11, uploadId: undefined}],
        ])('goes on with %s', async (_, nextValue) => {
            const {change, choose, getStatus} = await startField();

            await choose();
            await uploads[0]!.finish();
            await change({value: UPLOAD});
            await choose('dog.jpg');
            await change({value: nextValue as FileInputProps['value']});

            expect(uploads[1]!.signal!.aborted).toBe(false);
            expect(getStatus()).toBe('Uploading dog.jpg');
        });

        it.each([
            ['a file', UPLOAD],
            ['an empty field', null],
        ])('goes on when the app takes %s from the field late', async (_, lateValue) => {
            const {change, choose} = await startField({value: ROW_FILE});

            if (lateValue) {
                await choose();
                await uploads[0]!.finish();
            } else {
                await click(getButton('Remove')!);
            }

            await choose('dog.jpg');
            await change({value: lateValue});

            expect(uploads.at(-1)!.signal!.aborted).toBe(false);

            await change({value: OTHER_ROW_FILE});

            expect(uploads.at(-1)!.signal!.aborted).toBe(true);
        });

        it('ends an upload when an earlier upload of the field comes back', async () => {
            const {change, choose} = await startField();

            await choose();
            await uploads[0]!.finish();
            await change({value: UPLOAD});
            await change({value: OTHER_ROW_FILE});
            await choose('dog.jpg');
            await change({value: UPLOAD});

            expect(uploads[1]!.signal!.aborted).toBe(true);
        });

        it.each([{tableKey: 'tools'}, {column: 'manual'}])('starts a new field for %o', async (changes) => {
            const {change, choose, getStatus, onBusyChange, onChange} = await startField();

            await choose();
            await change(changes);

            expect(uploads[0]!.signal!.aborted).toBe(true);
            expect(getStatus()).toBe('');
            expect(onBusyChange.mock.calls).toEqual([[true], [false]]);

            await uploads[0]!.finish();

            expect(onChange).not.toHaveBeenCalled();
        });
    });

    describe('disabled', () => {
        it('blocks choosing and removing', async () => {
            const {getInput} = await startField({disabled: true, value: ROW_FILE});

            expect(getInput().disabled).toBe(true);
            expect(getButton('Remove')!.disabled).toBe(true);
        });

        it('goes on with an upload, still holds the form and lets the person cancel', async () => {
            const {change, choose, getGroup, getInput, getStatus, onSubmit, submit} = await startField();

            await choose();
            await change({disabled: true});

            expect(uploads[0]!.signal!.aborted).toBe(false);
            expect(getInput().getAttribute('aria-disabled')).toBe('true');

            const opening = new MouseEvent('click', {bubbles: true, cancelable: true});

            await act(async () => {
                getInput().dispatchEvent(opening);
            });

            expect(opening.defaultPrevented).toBe(true);

            await choose('dog.jpg');

            expect(uploads).toHaveLength(1);
            expect(getStatus()).toBe('Uploading cat.jpg');

            await submit();

            expect(onSubmit).not.toHaveBeenCalled();

            await click(getButton('Cancel')!);

            expect(getInput().disabled).toBe(true);
            expect(document.activeElement).toBe(getGroup());

            await submit();

            expect(onSubmit).toHaveBeenCalledTimes(1);
        });

        it('gives the focus to the group when Cancel goes away under it', async () => {
            const {change, choose, getGroup} = await startField();

            await choose();
            await change({disabled: true});

            getButton('Cancel')!.focus();

            await uploads[0]!.finish();

            expect(document.activeElement).toBe(getGroup());
        });

        it('lets the person remove the old file and try again after a failure', async () => {
            const {change, choose, onChange} = await startField({value: ROW_FILE});

            await choose();
            await change({disabled: true});
            await uploads[0]!.fail(notReceived());
            await click(getButton('Try again')!);

            expect(uploads).toHaveLength(2);

            await click(getButton('Remove')!);

            expect(onChange.mock.calls).toEqual([[null]]);
        });
    });
});
