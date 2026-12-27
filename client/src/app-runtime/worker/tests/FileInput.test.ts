import {fireEvent, waitFor} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {UPLOAD, installTestFileChoice} from '../../frame/tests/testFileChoice';
import {startFrameRuntime} from '../../frame/tests/testFrameRuntime';
import {stopTestRuntime} from './testRuntime';

import type {CallMessageI} from '../protocol';

vi.mock('../../frame/personEvents', () => ({isPersonEvent: () => true}));

const BUSY_MESSAGE = 'Wait until the file for "Photo" is uploaded.';
const FAILED_MESSAGE = 'The file for "Photo" was not uploaded. Try again, or click Cancel to save without it.';
const FINAL_MESSAGE = 'The file for "Photo" was not uploaded. Choose another one, or click Cancel to save without it.';
const TOO_LARGE_TO_SHOW = 'This picture is too large to be shown. It can only be saved as a file.';

const STOPPED_MESSAGE =
    'The upload of "cat.jpg" was stopped because the form changed. Choose the file again if you still need it.';

const ROW_FILE = {id: 9, isPicture: true, name: 'old.png', size: 2_621_440, type: 'image/png'};

const PHOTO_FIELD = `<FileInput column="photo" label="Photo" onChange={changePhoto} tableKey="requests" value={photo} />`;

describe('FileInput', () => {
    let choice: ReturnType<typeof installTestFileChoice>;

    beforeEach(() => {
        choice = installTestFileChoice();

        vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);
    });

    afterEach(stopTestRuntime);

    const startForm = async (fields = PHOTO_FIELD, initialPhoto: unknown = null, isStrict = false) => {
        const view = await startFrameRuntime(
            `
            import {StrictMode, useState} from 'react';
            import {Button, Dialog, FileInput, useTable} from '@bytechef/app';

            function Screen() {
                const [note, setNote] = useState('nothing');
                const [photo, setPhoto] = useState(${JSON.stringify(initialPhoto)});
                const [state, setState] = useState({});

                const requests = useTable('requests');
                const tools = useTable('tools');

                const changePhoto = (value) => {
                    setPhoto(value);
                    setNote((previousNote) => previousNote + ' | ' + JSON.stringify(value));
                };

                const changeLater = (later) => change({later})();

                const run = (write) => async () => {
                    try {
                        await write();

                        setNote('written');
                    } catch (error) {
                        setNote(error.message);
                    }
                };

                const change = (nextState) => () => setState((previousState) => ({...previousState, ...nextState}));

                return (
                    <main>
                        ${fields}
                        <Button onClick={run(() => requests.insert({item: 'a', photo}))}>Insert</Button>
                        <Button onClick={run(() => requests.insert({item: 'a'}))}>Insert without</Button>
                        <Button onClick={run(() => requests.update(1, {photo}))}>Update</Button>
                        <Button onClick={run(() => requests.update(2, {item: 'b'}))}>Update without</Button>
                        <Button onClick={run(() => requests.remove(1))}>Delete</Button>
                        <Button onClick={run(() => tools.insert({item: 'c'}))}>Other</Button>
                        <Button onClick={() => setPhoto(null)}>Clear</Button>
                        <Button onClick={() => setPhoto((previousPhoto) => previousPhoto && {...previousPhoto})}>
                            Refresh
                        </Button>
                        <Button onClick={() => setPhoto({...photo, id: 11, uploadId: undefined})}>Store</Button>
                        <Button onClick={() => setPhoto(${JSON.stringify({...ROW_FILE, id: 10, name: 'other.png'})})}>Other row</Button>
                        <Button onClick={change({isDisabled: true})}>Disable</Button>
                        <Button onClick={change({isGone: true})}>Take away</Button>
                        <Button onClick={change({tableKey: 'tools'})}>Change table</Button>
                        <Button onClick={change({label: 'Picture'})}>Rename</Button>
                        <p id="note">{note}</p>
                    </main>
                );
            }

            export default function App() {
                return ${isStrict ? '<StrictMode><Screen /></StrictMode>' : '<Screen />'};
            }
            `,
            ({method}: CallMessageI) => (method === 'list' ? {rows: [], total: 0} : {id: 1})
        );

        const {getCalls, getErrors, refusals, screen} = view;

        const getInput = (index = 0) =>
            view.root.querySelectorAll<HTMLInputElement>('input[type=file]')[index] as HTMLInputElement;

        const getNote = () => view.root.querySelector('#app-id-note')!.textContent;

        return {
            ...view,
            choose: async (name = 'cat.jpg', index = 0) => {
                choice.choose(getInput(index), new File(['bytes'], name));

                await waitFor(() => expect(screen.getAllByText(name).length).toBeGreaterThan(0));
            },
            expectNoErrors: () => {
                expect(getErrors()).toEqual([]);
                expect(refusals).toEqual([]);
            },
            getInput,
            getNote,
            getWrites: () => getCalls().filter(({method}) => method !== 'list'),
            press: async (name: string, note?: string) => {
                fireEvent.click(screen.getByRole('button', {name}));

                if (note !== undefined) {
                    await waitFor(() => expect(getNote()).toBe(note));
                }
            },
        };
    };

    const uploaded = {kind: 'fileUploaded', upload: UPLOAD} as const;

    const failed = {canRetry: true, kind: 'fileFailed', message: 'The file was not received completely.'} as const;

    describe('field', () => {
        it('is a group with a name, and ties hint, error and status to the input', async () => {
            const {expectNoErrors, getInput, screen} = await startForm(
                `<FileInput column="photo" error="Missing" hint="Up to 10 MB" label="Photo" onChange={changePhoto}
                    pictures required tableKey="requests" value={photo} />`,
                ROW_FILE
            );

            expect(screen.getByRole('group', {name: 'Photo'})).toHaveClass('app-field');
            expect(getInput()).toHaveAccessibleName('Photo Choose another file');
            expect(getInput()).toHaveAccessibleDescription('old.png, 2.5 MB Up to 10 MB Missing');
            expect(getInput()).toBeInvalid();
            expect(getInput()).not.toBeRequired();
            expect(getInput().accept).toBe('image/jpeg,image/png,image/webp');
            expect(screen.getByRole('alert')).toHaveTextContent('Missing');
            expectNoErrors();
        });

        it('asks for a file when it is required and empty', async () => {
            const {getInput, screen} = await startForm(PHOTO_FIELD.replace('label=', 'required label='));

            expect(getInput()).toBeRequired();
            expect(getInput()).not.toHaveAttribute('aria-invalid');
            expect(screen.queryByRole('button', {name: 'Remove'})).toBeNull();
            expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();
        });

        it.each([
            [900, '900 B'],
            [1024, '1.0 KB'],
            [81_234, '79 KB'],
            [10_485_760, '10 MB'],
        ])('shows a size of %i bytes as %s', async (size, text) => {
            const {screen} = await startForm(PHOTO_FIELD, {...ROW_FILE, size});

            expect(screen.getByRole('status')).toHaveTextContent(new RegExp(`^old\\.png, ${text}$`));
        });

        it.each([
            ['a stored picture that cannot be shown', {...ROW_FILE, isPicture: false}, true, true],
            ['a picture', ROW_FILE, true, false],
            ['another file', {...ROW_FILE, isPicture: false, type: 'application/pdf'}, true, false],
            ['a picture of another kind', {...ROW_FILE, isPicture: false, type: 'image/svg+xml'}, true, false],
            ['a field for any file', {...ROW_FILE, isPicture: false}, false, false],
        ])('says that a picture is too large to be shown only for %s', async (_, value, isPictures, isShown) => {
            const {getInput, screen} = await startForm(
                PHOTO_FIELD.replace('label=', `pictures={${isPictures}} label=`),
                value
            );

            expect(Boolean(screen.queryByText(TOO_LARGE_TO_SHOW))).toBe(isShown);
            expect((getInput().getAttribute('aria-describedby') || '').split(' ').length).toBeGreaterThan(1);
        });

        it.each([
            ['undefined', false],
            ['null', false],
            [JSON.stringify(UPLOAD), false],
            [JSON.stringify({...ROW_FILE, isPicture: false}), false],
            [`'desk.jpg'`, true],
            ['0', true],
            ['{}', true],
            ['[]', true],
        ])('tells the developer about the value %s: %s', async (value, isReported) => {
            const {getErrors, press, refusals, screen} = await startForm(PHOTO_FIELD.replace('{photo}', `{${value}}`));

            if (isReported) {
                expect(screen.queryByRole('button', {name: 'Remove'})).toBeNull();
                expect(screen.getByRole('status')).toBeEmptyDOMElement();
            }

            expect(refusals).toEqual([]);

            await press('Insert', 'written');

            expect(getErrors()).toEqual(
                isReported
                    ? [
                          expect.objectContaining({
                              message:
                                  'The prop value of FileInput must be the value of a File column, what onChange gave, ' +
                                  'or null.',
                          }),
                      ]
                    : []
            );
        });

        it('stays there with a very long label', async () => {
            const {choose, expectNoErrors, getInput, getNote, press} = await startForm(
                PHOTO_FIELD.replace('"Photo"', `{'Photo '.repeat(2000)}`)
            );

            await choose();
            await press('Insert');

            await waitFor(() => expect(getNote()).toMatch(/^Wait until/));

            expect(getNote()!.length).toBeLessThan(300);
            expect(getInput().validationMessage).toBe(getNote());
            expectNoErrors();
        });

        it('keeps the direction of a name from changing the text around it', async () => {
            const {choose, screen} = await startForm();

            await choose('photo\u202egnp.exe');

            expect(screen.getByText('photo\u202egnp.exe')).toHaveAttribute('dir', 'auto');
        });
    });

    describe('upload', () => {
        it('announces start and end, keeps the value meanwhile and gives the whole answer', async () => {
            const {answerFile, choose, expectNoErrors, fileMessages, getInput, getNote, screen} = await startForm(
                PHOTO_FIELD,
                ROW_FILE
            );

            const status = screen.getByRole('status');

            await choose();

            expect(status).toHaveTextContent(/^Uploading cat\.jpg$/);
            expect(getNote()).toBe('nothing');
            expect(getInput()).toBeEnabled();
            expect(fileMessages).toEqual([
                expect.objectContaining({column: 'photo', kind: 'chooseFile', pictures: false, tableKey: 'requests'}),
            ]);

            answerFile({kind: 'fileProgress', percent: 40, state: 'sending'});

            expect(screen.getByText('Uploading 40%')).toBeInTheDocument();

            answerFile(uploaded);

            await waitFor(() => expect(getNote()).toBe(`nothing | ${JSON.stringify(UPLOAD)}`));

            expect(screen.getByRole('status')).toBe(status);
            expect(status).toHaveTextContent(/^cat\.jpg, 5 B$/);
            expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();
            expect(screen.getByText('Choose another file')).toBeInTheDocument();
            expectNoErrors();
        });

        it('shows a failure, and Try again sends the same file', async () => {
            const {answerFile, choose, expectNoErrors, fileMessages, getInput, getNote, press, screen} =
                await startForm();

            await choose();

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(failed.message));

            expect(getInput()).toHaveAccessibleDescription(expect.stringContaining(failed.message));
            expect(screen.getByRole('status')).toBeEmptyDOMElement();

            await press('Try again');

            await waitFor(() => expect(fileMessages).toHaveLength(2));

            expect(screen.queryByRole('alert')).toBeNull();
            expect(screen.getByRole('status')).toHaveTextContent('Uploading cat.jpg');
            expect(screen.queryByRole('button', {name: 'Try again'})).toBeNull();
            await waitFor(() => expect(getInput()).toHaveFocus());

            answerFile(uploaded);

            await waitFor(() => expect(getNote()).toContain('upload-1'));

            expectNoErrors();
        });

        it('keeps the name when the failure arrives together with the start', async () => {
            const {answerFile, getInput, press, screen} = await startForm();

            const texts: string[] = [];

            const observer = new MutationObserver(() => texts.push(screen.getByRole('status').textContent!));

            observer.observe(screen.getByRole('status'), {characterData: true, childList: true, subtree: true});

            choice.choose(getInput(), new File(['bytes'], 'cat.jpg'));

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());

            await press('Try again');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Uploading cat.jpg'));

            observer.disconnect();

            expect(texts).not.toContain('Uploading ');
        });

        it('says next to the field why nothing is saved, tied to the input', async () => {
            const {answerFile, choose, getInput, screen} = await startForm();

            expect(screen.queryByText(BUSY_MESSAGE)).toBeNull();

            await choose();

            expect(getInput()).toHaveAccessibleDescription(`Uploading cat.jpg ${BUSY_MESSAGE}`);

            answerFile(failed);

            await waitFor(() => expect(screen.getByText(FAILED_MESSAGE)).toBeInTheDocument());

            expect(getInput()).toHaveAccessibleDescription(
                expect.stringContaining(`${failed.message} ${FAILED_MESSAGE}`)
            );
        });

        it('offers no second try when it does not help', async () => {
            const {answerFile, choose, getInput, press, screen} = await startForm();

            await choose();

            answerFile({canRetry: false, kind: 'fileFailed', message: 'The file is empty'});

            await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('The file is empty'));

            expect(screen.getByText(FINAL_MESSAGE)).toBeInTheDocument();
            expect(getInput().validationMessage).toBe(FINAL_MESSAGE);

            await press('Insert', FINAL_MESSAGE);

            expect(screen.queryByRole('button', {name: 'Try again'})).toBeNull();
            expect(screen.getByRole('button', {name: 'Cancel'})).toBeEnabled();
        });

        it.each(['busy', 'failed'])(
            'Cancel keeps the old value and focuses the field while it is %s',
            async (state) => {
                const {answerFile, choose, fileMessages, getInput, getNote, press, screen} = await startForm(
                    PHOTO_FIELD,
                    ROW_FILE
                );

                await choose();

                if (state === 'failed') {
                    answerFile(failed);

                    await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
                }

                await press('Cancel');

                await waitFor(() => expect(getInput()).toHaveFocus());

                expect(screen.getByRole('status')).toHaveTextContent('old.png, 2.5 MB');
                expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();
                expect(getNote()).toBe('nothing');
                expect(fileMessages.at(-1)!.kind).toBe(state === 'busy' ? 'cancelFile' : 'chooseFile');
            }
        );

        it.each(['idle', 'busy', 'failed'])('Remove gives null and focuses the field while it is %s', async (state) => {
            const {answerFile, choose, getInput, press, screen} = await startForm(PHOTO_FIELD, ROW_FILE);

            if (state !== 'idle') {
                await choose();
            }

            if (state === 'failed') {
                answerFile(failed);

                await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
            }

            await press('Remove', 'nothing | null');

            await waitFor(() => expect(getInput()).toHaveFocus());

            expect(screen.getByRole('status')).toBeEmptyDOMElement();
            expect(screen.queryByRole('button', {name: 'Remove'})).toBeNull();
            expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();
        });

        it('drops an answer that was on its way when the person canceled', async () => {
            const {answerFile, choose, getInput, getNote, holdUi, press, releaseUi, screen} = await startForm();

            await choose();

            holdUi();

            await press('Cancel');

            answerFile({kind: 'fileProgress', percent: 100, state: 'sending'});
            answerFile(uploaded);

            await press('Insert', 'nothing');

            releaseUi();

            await waitFor(() => expect(getInput()).toHaveFocus());
            await waitFor(() => expect(getNote()).toBe('written'));

            expect(screen.getByRole('status')).toBeEmptyDOMElement();
        });

        it('keeps a file that was chosen before the click on Cancel arrived', async () => {
            const {answerFile, choose, expectNoErrors, fileMessages, getInput, getNote, holdUi, press, releaseUi} =
                await startForm();

            await choose();

            holdUi();

            await press('Cancel');

            choice.choose(getInput(), new File(['bytes'], 'dog.jpg'));

            await press('Insert');

            releaseUi();

            await waitFor(() => expect(getNote()).toBe(BUSY_MESSAGE));

            expect(fileMessages.map(({kind}) => kind)).toEqual(['chooseFile', 'cancelFile', 'chooseFile']);

            answerFile(uploaded);

            await waitFor(() => expect(getNote()).toContain('upload-1'));

            expectNoErrors();
        });

        it('is over when the app fails while it takes the file', async () => {
            const {answerFile, choose, getInput, getWrites, press, screen} = await startForm(
                PHOTO_FIELD.replace('{changePhoto}', `{() => { throw new Error('Broken app'); }}`)
            );

            await choose();

            answerFile(uploaded);

            await waitFor(() => expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull());

            expect(getInput().validationMessage).toBe('');
            expect(screen.getByRole('status')).toBeEmptyDOMElement();

            await press('Insert', 'written');

            expect(getWrites()).toHaveLength(1);
        });

        it('is over when the description of the field is no longer valid', async () => {
            const {choose, fileMessages, press, root, screen} = await startForm(
                PHOTO_FIELD.replace('"photo"', `{'"'.repeat(1000)}`)
                    .replace('"requests"', `{'"'.repeat(1000)}`)
                    .replace('"Photo"', `{state.label ? '\\u0001'.repeat(200) : 'Photo'}`)
            );

            await choose();
            await press('Rename');

            await waitFor(() => expect(root.querySelector('input[type=file]')).toBeNull());

            expect(fileMessages.at(-1)!.kind).toBe('cancelFile');

            await waitFor(() => expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull());

            expect(screen.getByRole('status')).toBeEmptyDOMElement();
        });

        it('breaks a long label and the texts of the field', async () => {
            const {answerFile, choose, screen} = await startForm(PHOTO_FIELD.replace('"Photo"', `{'x'.repeat(200)}`));

            await choose();

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());

            for (const element of [
                screen.getByText('x'.repeat(200)),
                screen.getByRole('alert'),
                screen.getByText(/was not uploaded/),
            ]) {
                expect(element).toHaveStyle({overflowWrap: 'anywhere'});
            }
        });

        it('gives the focus to the field when Cancel goes away under it', async () => {
            const {answerFile, choose, getInput, screen} = await startForm();

            await choose();

            screen.getByRole('button', {name: 'Cancel'}).focus();

            answerFile(uploaded);

            await waitFor(() => expect(getInput()).toHaveFocus());
        });

        it('does not take the focus when it is elsewhere', async () => {
            const {answerFile, choose, screen} = await startForm();

            await choose();

            const button = screen.getByRole('button', {name: 'Other'});

            button.focus();

            answerFile(uploaded);

            await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

            expect(button).toHaveFocus();
        });

        it('does not submit the form or reach the parts around it with its buttons', async () => {
            const {answerFile, choose, getNote, press, screen} = await startForm(
                `<form onSubmit={() => setNote('sent')}><div onClick={() => setNote('clicked')}
                    onKeyDown={() => setNote('pressed')}>${PHOTO_FIELD}</div></form>`,
                ROW_FILE
            );

            await choose();

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());

            for (const name of ['Try again', 'Cancel', 'Remove']) {
                fireEvent.keyDown(screen.getByRole('button', {name}), {key: 'Enter'});

                await press(name);
            }

            await waitFor(() => expect(getNote()).toBe('nothing | null'));
        });
    });

    describe('value and place', () => {
        it('is empty when the app sets null after a save', async () => {
            const {answerFile, choose, getWrites, press, screen} = await startForm();

            await choose();

            answerFile(uploaded);

            await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

            await press('Insert', 'written');

            expect(getWrites()).toEqual([
                expect.objectContaining({method: 'insert', values: {item: 'a', photo: {uploadId: 'upload-1'}}}),
            ]);

            await press('Clear');

            await waitFor(() => expect(screen.getByRole('status')).toBeEmptyDOMElement());

            expect(screen.getByText('Choose a file')).toBeInTheDocument();
        });

        it.each(['busy', 'failed'])('ends an upload that is %s when the app shows another row', async (state) => {
            const {answerFile, choose, expectNoErrors, fileMessages, getInput, getNote, press, screen} =
                await startForm(PHOTO_FIELD, ROW_FILE);

            await choose();

            if (state === 'failed') {
                answerFile(failed);

                await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());
            }

            await press('Other row');

            await waitFor(() =>
                expect(screen.getByRole('status')).toHaveTextContent(`other.png, 2.5 MB${STOPPED_MESSAGE}`)
            );

            expect(getInput()).toHaveAccessibleDescription(expect.stringContaining(STOPPED_MESSAGE));
            expect(screen.queryByRole('alert')).toBeNull();

            expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull();

            await waitFor(() => expect(getInput().validationMessage).toBe(''));

            expect(fileMessages.map(({kind}) => kind)).toEqual(
                state === 'busy' ? ['chooseFile', 'cancelFile'] : ['chooseFile']
            );
            expect(getInput()).not.toHaveFocus();

            answerFile(uploaded, fileMessages[0].requestId);

            await press('Insert', 'written');

            expect(getNote()).toBe('written');
            expect(screen.getByRole('status')).toHaveTextContent(STOPPED_MESSAGE);
            expectNoErrors();
        });

        it.each(['the next choice', 'Remove', 'Clear', 'Cancel'])(
            'says that an upload was stopped until %s',
            async (end) => {
                const {choose, getInput, press, screen} = await startForm(PHOTO_FIELD, ROW_FILE);

                const status = screen.getByRole('status');

                await choose();
                await press('Other row');

                await waitFor(() => expect(status).toHaveTextContent(STOPPED_MESSAGE));

                await press('Refresh');
                await press('Update', 'written');

                expect(status).toHaveTextContent(STOPPED_MESSAGE);

                if (end === 'Remove' || end === 'Clear') {
                    await press(end);

                    await waitFor(() => expect(status).toBeEmptyDOMElement());

                    return;
                }

                choice.choose(getInput(), new File(['bytes'], 'dog.jpg'));

                await waitFor(() => expect(status).toHaveTextContent(/^Uploading dog\.jpg$/));

                if (end === 'Cancel') {
                    await press('Cancel');

                    await waitFor(() => expect(status).toHaveTextContent(/^other\.png, 2\.5 MB$/));
                }
            }
        );

        it('ends an upload when the app empties the field or fills an empty one', async () => {
            const {choose, fileMessages, press} = await startForm(PHOTO_FIELD, ROW_FILE);

            await choose();
            await press('Clear');

            await waitFor(() => expect(fileMessages.at(-1)!.kind).toBe('cancelFile'));

            await choose('dog.jpg');
            await press('Clear');
            await press('Refresh');
            await press('Insert', BUSY_MESSAGE);

            expect(fileMessages.at(-1)!.kind).toBe('chooseFile');

            await press('Other row');

            await waitFor(() => expect(fileMessages.at(-1)!.kind).toBe('cancelFile'));
        });

        it.each([
            ['a new object for the same file', ['Refresh', 'Refresh']],
            ['the stored file in place of the upload', ['Store', 'Refresh']],
        ])('goes on with %s', async (_, names) => {
            const {answerFile, choose, fileMessages, getInput, getNote, press, screen} = await startForm();

            await choose();

            answerFile(uploaded);

            await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

            choice.choose(getInput(), new File(['bytes'], 'dog.jpg'));

            for (const name of names) {
                await press(name);
            }

            await press('Insert', BUSY_MESSAGE);

            answerFile({kind: 'fileUploaded', upload: {...UPLOAD, name: 'dog.jpg', uploadId: 'upload-2'}});

            await waitFor(() => expect(getNote()).toContain('upload-2'));

            expect(fileMessages.map(({kind}) => kind)).toEqual(['chooseFile', 'chooseFile']);
        });

        it.each([
            ['a file', 'uploaded', '{changeLater}'],
            ['an empty field', 'removed', '{changeLater}'],
        ])('goes on when the app takes %s from the field late', async (_, kind, handler) => {
            const {answerFile, choose, fileMessages, getInput, press, screen} = await startForm(
                PHOTO_FIELD.replace('{changePhoto}', handler) +
                    `<Button onClick={() => setPhoto(state.later)}>Apply</Button>`,
                ROW_FILE
            );

            if (kind === 'uploaded') {
                await choose();

                answerFile(uploaded);

                await waitFor(() => expect(screen.queryByRole('button', {name: 'Cancel'})).toBeNull());
            } else {
                await press('Remove');
            }

            choice.choose(getInput(), new File(['bytes'], 'dog.jpg'));

            await press('Apply');

            await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Uploading dog.jpg'));

            await press('Insert', BUSY_MESSAGE);

            expect(fileMessages.at(-1)!.kind).toBe('chooseFile');

            await press('Other row');

            await waitFor(() => expect(fileMessages.at(-1)!.kind).toBe('cancelFile'));
        });

        it('starts a new field for another table and drops the late answer', async () => {
            const {answerFile, choose, fileMessages, getNote, press, screen} = await startForm(
                PHOTO_FIELD.replace('"requests"', `{state.tableKey || 'requests'}`)
            );

            await choose();
            await press('Change table');

            await waitFor(() => expect(fileMessages.at(-1)!.kind).toBe('cancelFile'));

            answerFile(uploaded, fileMessages[0].requestId);

            expect(screen.getByRole('status')).toBeEmptyDOMElement();

            await press('Insert', 'written');

            expect(getNote()).toBe('written');
        });

        it('keeps two fields apart', async () => {
            const {answerFile, choose, fileMessages, getNote, press, screen} = await startForm(
                PHOTO_FIELD +
                    `<FileInput column="manual" label={<b>Manual</b>} onChange={(value) => setNote(value.name)}
                        tableKey="requests" value={null} />`
            );

            await choose('cat.jpg', 0);
            await choose('guide.pdf', 1);

            await press('Insert', BUSY_MESSAGE);

            answerFile(uploaded, fileMessages[0].requestId);

            await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

            await press('Insert', 'Wait until the file for "manual" is uploaded.');

            answerFile({kind: 'fileUploaded', upload: {...UPLOAD, name: 'guide.pdf'}}, fileMessages[1].requestId);

            await waitFor(() => expect(getNote()).toBe('guide.pdf'));

            await press('Insert', 'written');
        });
    });

    describe('disabled', () => {
        const FIELD = PHOTO_FIELD.replace('label=', 'disabled={state.isDisabled} label=');

        it('blocks choosing and removing', async () => {
            const {getInput, press, screen} = await startForm(FIELD, ROW_FILE);

            await press('Disable');

            await waitFor(() => expect(getInput()).toBeDisabled());

            expect(screen.getByRole('button', {name: 'Remove'})).toBeDisabled();
            expect(screen.getByRole('group')).toBeEnabled();
        });

        it('goes on with an upload, says why nothing is saved, and lets the person cancel', async () => {
            const {choose, fileMessages, getInput, press, screen} = await startForm(FIELD);

            await choose();

            await press('Disable');

            await waitFor(() => expect(getInput()).toBeDisabled());

            expect(fileMessages).toHaveLength(1);
            expect(screen.getByText(BUSY_MESSAGE)).toBeInTheDocument();

            await press('Insert');

            await waitFor(() => expect(screen.getAllByText(BUSY_MESSAGE)).toHaveLength(2));

            await press('Cancel');

            await waitFor(() => expect(screen.getByRole('group')).toHaveFocus());

            await press('Insert', 'written');

            expect(screen.queryByText(BUSY_MESSAGE)).toBeNull();
        });

        it('lets the person remove the old file and try again after a failure', async () => {
            const {answerFile, choose, fileMessages, press, screen} = await startForm(FIELD, ROW_FILE);

            await choose();
            await press('Disable');

            answerFile(failed);

            await waitFor(() => expect(screen.getByText(FAILED_MESSAGE)).toBeInTheDocument());

            await press('Try again');

            await waitFor(() => expect(fileMessages).toHaveLength(2));

            await press('Remove', 'nothing | null');

            expect(fileMessages.at(-1)!.kind).toBe('cancelFile');

            await waitFor(() => expect(screen.getByRole('group')).toHaveFocus());
        });

        it('says on its group why a form is not sent', async () => {
            const {choose, press, screen} = await startForm(
                `<form onSubmit={() => setNote('sent')}>${FIELD}<button type="submit">Send</button></form>`
            );

            await choose();
            await press('Disable');

            await waitFor(() => expect(screen.getByRole('group').querySelector('input')).toBeDisabled());

            await press('Send');

            expect(screen.getByRole('group')).toHaveFocus();
            expect(screen.getByRole('group')).toHaveAccessibleDescription(BUSY_MESSAGE);
        });
    });

    describe('held saves', () => {
        it.each([false, true])('holds saves while a file is uploaded, in strict mode: %s', async (isStrict) => {
            const {answerFile, choose, expectNoErrors, getWrites, press, screen} = await startForm(
                PHOTO_FIELD,
                null,
                isStrict
            );

            await choose();

            for (const name of ['Insert', 'Insert without', 'Update', 'Update without']) {
                await press('Delete', 'written');
                await press(name, BUSY_MESSAGE);
            }

            await press('Other', 'written');

            expect(getWrites().map(({key, method}) => `${key} ${method}`)).toEqual([
                ...Array(4).fill('requests delete'),
                'tools insert',
            ]);

            answerFile(uploaded);

            await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

            await press('Insert', 'written');
            expectNoErrors();
        });

        it('holds after a failure only an insert and an update that names the column', async () => {
            const {answerFile, choose, press, screen} = await startForm();

            await choose();

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());

            await press('Insert', FAILED_MESSAGE);
            await press('Update without', 'written');
            await press('Insert without', FAILED_MESSAGE);
            await press('Delete', 'written');
            await press('Update', FAILED_MESSAGE);
            await press('Other', 'written');
        });

        it('holds everything again from the click on Try again on', async () => {
            const {answerFile, choose, holdUi, press, releaseUi, screen} = await startForm();

            await choose();

            answerFile(failed);

            await waitFor(() => expect(screen.getByRole('alert')).toBeInTheDocument());

            holdUi();

            await press('Try again');
            await press('Update without');

            releaseUi();

            await waitFor(() => expect(screen.getByText(BUSY_MESSAGE)).toBeInTheDocument());
        });

        it.each([
            ['Cancel', 'Cancel', null],
            ['Remove', 'Remove', ROW_FILE],
            ['taking the field away', 'Take away', null],
        ])('is over after %s', async (_, button, photo) => {
            const {choose, press} = await startForm(`{!state.isGone && ${PHOTO_FIELD}}`, photo);

            await choose();

            await press('Insert', BUSY_MESSAGE);
            await press(button);
            await press('Insert', 'written');
        });

        it('is over when the dialog around the field closes, and goes on while the field is only hidden', async () => {
            const {choose, press} = await startForm(
                `<Dialog open={!state.isGone} title="New">
                    <div style={{display: state.isDisabled ? 'none' : 'block'}}>${PHOTO_FIELD}</div>
                </Dialog>`
            );

            await choose();

            await press('Disable');
            await press('Insert', BUSY_MESSAGE);
            await press('Take away');
            await press('Insert', 'written');
        });

        it('goes on under the new label', async () => {
            const {choose, press} = await startForm(PHOTO_FIELD.replace('"Photo"', `{state.label || 'Photo'}`));

            await choose();

            await press('Rename');
            await press('Insert', 'Wait until the file for "Picture" is uploaded.');
            await press('Cancel');
            await press('Insert', 'written');
        });

        it('is over before the app gets the file, so an app can save it at once', async () => {
            const {answerFile, choose, getNote, getWrites} = await startForm(
                PHOTO_FIELD.replace('{changePhoto}', '{(value) => run(() => requests.update(1, {photo: value}))()}')
            );

            await choose();

            answerFile(uploaded);

            await waitFor(() => expect(getNote()).toBe('written'));

            expect(getWrites()).toEqual([
                expect.objectContaining({method: 'update', values: {photo: {uploadId: 'upload-1'}}}),
            ]);
        });
    });
});
