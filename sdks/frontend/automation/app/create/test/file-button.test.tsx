// @vitest-environment jsdom
import {act} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {downloadFile as downloadRealFile} from '../../library/src/files/downloads';
import {FileButton, type FileButtonProps} from '../template/src/components/files/file-button';
import {downloadFile, FileError} from './fake-files';
import {click, getButton, removeAll, render} from './render';

type DownloadOptionsType = Parameters<typeof downloadFile>[0];

interface StartedDownloadI extends DownloadOptionsType {
    fail: (error: Error) => Promise<void>;
    finish: () => Promise<void>;
}

const NOT_FOUND_MESSAGE = 'The file does not exist';
const SIGN_IN_MESSAGE = 'You are not signed in. Sign in, then try again.';

describe('FileButton', () => {
    const createObjectURL = vi.fn((_: Blob) => 'blob:saved');

    let downloads: StartedDownloadI[] = [];

    beforeEach(() => {
        downloads = [];

        createObjectURL.mockClear();

        Object.assign(URL, {createObjectURL, revokeObjectURL: vi.fn()});

        downloadFile.mockReset();

        downloadFile.mockImplementation(
            (options) =>
                new Promise((resolve, reject) => {
                    downloads.push({
                        ...options,
                        fail: (error) => act(async () => reject(error)),
                        finish: () => act(async () => resolve()),
                    });
                })
        );
    });

    afterEach(async () => {
        await removeAll();

        vi.unstubAllGlobals();
    });

    const startButton = async (initialProps: Partial<FileButtonProps> = {}) => {
        const onRowClick = vi.fn();
        const onSubmit = vi.fn();

        let props: FileButtonProps = {
            children: 'Save the photo',
            column: 'photo',
            rowId: 1,
            tableKey: 'requests',
            ...initialProps,
        };

        const createRow = () => (
            <form onClick={onRowClick} onSubmit={onSubmit}>
                <FileButton {...props} />
            </form>
        );

        const {container, show} = await render(createRow());

        return {
            change: (changes: Partial<FileButtonProps>) => {
                props = {...props, ...changes};

                return show(createRow());
            },
            getAlert: () => container.querySelector('[role=alert]'),
            getButton: () => container.querySelector('button')!,
            getLink: () => container.querySelector('a'),
            onRowClick,
            onSubmit,
        };
    };

    it('is never wider than its place, cuts its text and has the whole text in its name and title', async () => {
        const name = `${'long'.repeat(50)}.pdf`;

        const {change, getButton: getOwnButton} = await startButton({children: ['Save ', name]});

        const button = getOwnButton();

        expect(button.className.split(' ')).toEqual(expect.arrayContaining(['max-w-full', 'min-w-0', 'shrink']));
        expect(button.textContent).toBe(`Save ${name}`);
        expect(button.title).toBe(`Save ${name}`);
        expect(button.children).toHaveLength(1);
        expect(button.children[0]!.className).toBe('truncate');

        await change({children: [<svg key="icon" />, 'Save ', name]});

        expect(button.children).toHaveLength(2);
        expect(button.children[0]!.tagName).toBe('svg');
        expect(button.children[1]!.textContent).toBe(`Save ${name}`);

        await change({children: <svg />});

        expect(button.hasAttribute('title')).toBe(false);
    });

    it('has a title only when all its parts are texts and icons', async () => {
        const Icon = () => <svg />;

        const {change, getButton: getOwnButton} = await startButton({
            children: [
                <svg key="svg">
                    <path />
                </svg>,
                <Icon key="icon" />,
                'Save b.jpg',
            ],
        });

        expect(getOwnButton().title).toBe('Save b.jpg');

        await change({children: ['Save ', <b key="name">b.jpg</b>]});

        expect(getOwnButton().textContent).toBe('Save b.jpg');
        expect(getOwnButton().hasAttribute('title')).toBe(false);
    });

    it('downloads once for a double click and is busy meanwhile, without losing the focus', async () => {
        const {getAlert, getButton: getOwnButton, onRowClick, onSubmit} = await startButton();

        const button = getOwnButton();

        expect(button).toBe(getButton('Save the photo'));
        expect(button.type).toBe('button');
        expect(button.hasAttribute('aria-busy')).toBe(false);

        button.focus();

        await act(async () => {
            button.click();
            button.click();
        });

        await click(button);

        expect(downloads).toEqual([expect.objectContaining({column: 'photo', rowId: 1, tableKey: 'requests'})]);
        expect(button.getAttribute('aria-busy')).toBe('true');
        expect(button.getAttribute('aria-disabled')).toBe('true');
        expect(button.disabled).toBe(false);
        expect(document.activeElement).toBe(button);

        await downloads[0]!.finish();

        expect(button.hasAttribute('aria-busy')).toBe(false);
        expect(button.hasAttribute('aria-disabled')).toBe(false);
        expect(getAlert()).toBeNull();
        expect(onRowClick).not.toHaveBeenCalled();
        expect(onSubmit).not.toHaveBeenCalled();

        await click(button);

        expect(downloads).toHaveLength(2);
    });

    it('shows a failure beside the button until the next click', async () => {
        const {getAlert, getButton: getOwnButton, getLink} = await startButton();

        await click(getOwnButton());
        await downloads[0]!.fail(new FileError(NOT_FOUND_MESSAGE));

        expect(getAlert()!.textContent).toBe(NOT_FOUND_MESSAGE);
        expect(getOwnButton().nextElementSibling).toBe(getAlert());
        expect(getAlert()!.className.split(' ')).toContain('ms-2');
        expect(getOwnButton().hasAttribute('aria-busy')).toBe(false);
        expect(getLink()).toBeNull();

        await click(getOwnButton());

        expect(downloads).toHaveLength(2);
        expect(getAlert()).toBeNull();
    });

    it('offers to sign in within a new tab when the session ended', async () => {
        const {getAlert, getButton: getOwnButton, getLink, onRowClick} = await startButton();

        await click(getOwnButton());
        await downloads[0]!.fail(new FileError(SIGN_IN_MESSAGE, {canRetry: true, needsSignIn: true}));

        const link = getLink()!;

        expect(getAlert()!.textContent).toBe(`${SIGN_IN_MESSAGE} Sign in`);
        expect(getAlert()!.contains(link)).toBe(true);
        expect(link.textContent).toBe('Sign in');
        expect(link.getAttribute('href')).toBe('/auth/login?returnTo=/');
        expect(link.target).toBe('_blank');
        expect(link.rel).toBe('noopener');

        link.addEventListener('click', (event) => event.preventDefault());

        await click(link);

        expect(onRowClick).not.toHaveBeenCalled();
    });

    it.each([{rowId: 2}, {column: 'scan'}, {tableKey: 'other'}])(
        'starts anew for %j and lets the download of the old one finish',
        async (changes) => {
            const {change, getAlert, getButton: getOwnButton} = await startButton();

            await click(getOwnButton());
            await change(changes);

            expect(getOwnButton().hasAttribute('aria-busy')).toBe(false);
            expect(downloads[0]!.signal?.aborted).not.toBe(true);

            await click(getOwnButton());

            expect(downloads[1]).toMatchObject(changes);

            await downloads[0]!.fail(new FileError(NOT_FOUND_MESSAGE));

            expect(getAlert()).toBeNull();
            expect(getOwnButton().getAttribute('aria-busy')).toBe('true');
        }
    );

    it('stays disabled', async () => {
        const {getButton: getOwnButton} = await startButton({disabled: true});

        await click(getOwnButton());

        expect(getOwnButton().disabled).toBe(true);
        expect(downloads).toHaveLength(0);
    });

    describe.each(['page.html', 'drawing.svg'])('for %s', (name) => {
        it('leaves the file to downloadFile and makes no address and no link', async () => {
            const {getButton: getOwnButton, getLink} = await startButton({children: `Save ${name}`});

            await click(getOwnButton());
            await downloads[0]!.finish();

            expect(createObjectURL).not.toHaveBeenCalled();
            expect(getLink()).toBeNull();
        });

        it('has it saved and never opened', async () => {
            const offeredLinks: HTMLAnchorElement[] = [];

            const openWindow = vi.fn();

            vi.stubGlobal('open', openWindow);

            vi.stubGlobal(
                'fetch',
                vi.fn(
                    async () =>
                        new Response('<script>', {
                            headers: {
                                'Content-Disposition': `attachment; filename="${name}"`,
                                'Content-Type': 'application/octet-stream',
                            },
                        })
                )
            );

            const clickLink = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
                this: HTMLAnchorElement
            ) {
                offeredLinks.push(this);
            });

            downloadFile.mockImplementation(downloadRealFile);

            const {getButton: getOwnButton} = await startButton();

            await click(getOwnButton());

            await act(() => vi.waitFor(() => expect(offeredLinks).toHaveLength(1), {timeout: 5000}));

            clickLink.mockRestore();

            const [link] = offeredLinks;

            expect(link!.download).toBe(name);
            expect(link!.hasAttribute('target')).toBe(false);
            expect(createObjectURL.mock.calls[0]![0].type).toBe('application/octet-stream');
            expect(openWindow).not.toHaveBeenCalled();
            expect(document.querySelector('iframe, object, embed')).toBeNull();
            expect(getOwnButton().hasAttribute('aria-busy')).toBe(false);
        });
    });
});
