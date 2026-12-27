import {fireEvent, waitFor} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {startFrameRuntime} from '../../frame/tests/testFrameRuntime';
import {installTestPictures} from '../../frame/tests/testPictures';
import {stopTestRuntime} from './testRuntime';

vi.mock('../../frame/personEvents', () => ({isPersonEvent: () => true}));

const ROW_FILE = {id: 9, isPicture: true, name: 'old.png', size: 2_621_440, type: 'image/png'};

const UPLOAD = {isPicture: true, name: 'new.png', size: 5, type: 'image/png', uploadId: 'upload-1'};

const startView = (view: string) =>
    startFrameRuntime(`
        import {useState} from 'react';
        import {Button, FileButton, Picture, Table} from '@bytechef/app';

        export default function App() {
            const [count, setCount] = useState(0);
            const [rowId, setRowId] = useState(1);

            return (
                <main>
                    <div onClick={() => setCount(count + 1)}>${view}</div>
                    <Button onClick={() => setRowId(2)}>Next</Button>
                    <output>{count}</output>
                </main>
            );
        }
    `);

describe('Picture', () => {
    let observedView: ReturnType<typeof installTestPictures>;

    beforeEach(() => {
        observedView = installTestPictures();
    });

    afterEach(async () => {
        await stopTestRuntime();

        vi.unstubAllGlobals();
    });

    const startPicture = async (file: string, extra = 'rowId={5}') => {
        const view = await startView(
            `<Picture alt="A chair" column="photo" file={${file}} tableKey="requests" ${extra} />`
        );

        const container = view.root.querySelector('.picture')!;

        observedView.see(container);

        return {
            ...view,
            container,
            press: async () => {
                fireEvent.click(container);

                await waitFor(() => expect(view.root.querySelector('output')).toHaveTextContent('1'));
            },
        };
    };

    it.each([
        ['', 'picture-medium'],
        ['size="small"', 'picture-small'],
        ['size="large"', 'picture-large'],
    ])('asks for the picture of a row with %j', async (size, className) => {
        const {container, fileMessages, getErrors, refusals} = await startPicture(
            JSON.stringify(ROW_FILE),
            `rowId={5} ${size}`
        );

        expect(container).toHaveClass(className);
        expect(fileMessages).toEqual([
            {column: 'photo', kind: 'loadPicture', requestId: 0, rowId: 5, tableKey: 'requests', version: 1},
        ]);
        expect([...getErrors(), ...refusals]).toEqual([]);
    });

    it.each([
        ['null', 'null', 'rowId={5}'],
        ["an upload's answer", JSON.stringify(UPLOAD), ''],
        ['a file that is no picture', JSON.stringify({...ROW_FILE, isPicture: false}), 'rowId={5}'],
    ])('shows the alt text and asks for nothing for %s', async (_, file, extra) => {
        const {container, fileMessages, getErrors, refusals} = await startPicture(file, extra);

        expect(container).toHaveTextContent('A chair');
        expect(fileMessages).toEqual([]);
        expect([...getErrors(), ...refusals]).toEqual([]);
    });

    it.each([
        ['undefined', 'undefined'],
        ['a name', `'desk.jpg'`],
        ['a file with another isPicture', JSON.stringify({...ROW_FILE, isPicture: 'true'})],
    ])('shows the alt text and tells the developer once about %s', async (_, file) => {
        const {container, fileMessages, getErrors, press, refusals} = await startPicture(file);

        expect(container).toHaveTextContent('A chair');

        await press();

        expect(fileMessages).toEqual([]);
        expect(refusals).toEqual([]);
        expect(getErrors()).toEqual([
            expect.objectContaining({
                message:
                    'The prop file of Picture must be the value of a File column, such as row.photo, or null. ' +
                    "It is undefined when the row has no such column or the row isn't loaded yet.",
            }),
        ]);
    });

    it('stays there with a very long alt text', async () => {
        const {container, refusals} = await startView(
            `<Picture alt={'chair '.repeat(5000)} column="photo" file={null} rowId={5} tableKey="requests" />`
        ).then((view) => ({...view, container: view.root.querySelector('.picture')!}));

        expect(container).toHaveTextContent(/^chair chair/);
        expect(refusals).toEqual([]);
    });
});

describe('FileButton', () => {
    afterEach(stopTestRuntime);

    const BUTTON = `<FileButton column="photo" rowId={rowId} tableKey="requests">Save the photo</FileButton>`;

    it('is busy while the file is loaded, and free afterwards', async () => {
        const {answerFile, fileMessages, getErrors, refusals, root, screen} = await startView(BUTTON);

        const button = screen.getByRole('button', {name: 'Save the photo'});

        expect(button).toHaveClass('app-secondary');
        expect(button).toHaveAttribute('type', 'button');
        expect(button).not.toHaveAttribute('aria-busy');

        fireEvent.click(button);
        fireEvent.click(button);

        await waitFor(() => expect(button).toHaveAttribute('aria-busy', 'true'));

        expect(button).toHaveAttribute('aria-disabled', 'true');
        expect(button).toBeEnabled();
        expect(fileMessages).toEqual([
            {column: 'photo', kind: 'saveFile', requestId: 0, rowId: 1, tableKey: 'requests', version: 1},
        ]);

        answerFile({kind: 'fileReady'});

        await waitFor(() => expect(button).not.toHaveAttribute('aria-busy'));

        expect(button).not.toHaveAttribute('aria-disabled');
        expect(screen.queryByRole('alert')).toBeNull();
        expect(root.querySelector('output')).toHaveTextContent('0');
        expect([...getErrors(), ...refusals]).toEqual([]);
    });

    it('shows an error until the next click', async () => {
        const {answerFile, screen} = await startView(BUTTON);

        const button = screen.getByRole('button', {name: 'Save the photo'});

        fireEvent.click(button);

        answerFile({canRetry: false, kind: 'fileFailed', message: 'The file does not exist'});

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('The file does not exist'));

        expect(button).not.toHaveAttribute('aria-busy');

        fireEvent.click(button);

        await waitFor(() => expect(screen.queryByRole('alert')).toBeNull());
    });

    it('starts anew for another row', async () => {
        const {fileMessages, screen} = await startView(BUTTON);

        fireEvent.click(screen.getByRole('button', {name: 'Save the photo'}));

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Save the photo'})).toHaveAttribute('aria-busy', 'true')
        );

        fireEvent.click(screen.getByRole('button', {name: 'Next'}));

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Save the photo'})).not.toHaveAttribute('aria-busy')
        );

        fireEvent.click(screen.getByRole('button', {name: 'Save the photo'}));

        await waitFor(() => expect(fileMessages).toHaveLength(2));

        expect(fileMessages[1]).toMatchObject({kind: 'saveFile', rowId: 2});
    });

    it('takes a variant and stays disabled', async () => {
        const {fileMessages, screen} = await startView(
            BUTTON.replace('<FileButton', '<FileButton disabled variant="ghost"')
        );

        const button = screen.getByRole('button', {name: 'Save the photo'});

        fireEvent.click(button);

        expect(button).toBeDisabled();
        expect(button).toHaveClass('app-ghost');
        expect(fileMessages).toEqual([]);
    });
});

describe('Table', () => {
    afterEach(stopTestRuntime);

    it('shows the name of a file', async () => {
        const {screen} = await startView(
            `<Table columns={[{key: 'photo', title: 'Photo'}]} rows={[{id: 1, photo: ${JSON.stringify(ROW_FILE)}}, {id: 2, photo: null}]} />`
        );

        expect(screen.getAllByRole('cell').map(({textContent}) => textContent)).toEqual(['old.png', '']);
    });
});
