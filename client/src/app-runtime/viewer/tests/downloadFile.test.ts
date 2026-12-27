import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {DOWNLOAD_TOO_LARGE_MESSAGE, MAXIMUM_DOWNLOAD_BYTES} from '../../shared/download';
import {saveFile, toCsv, toDownloadFile, toFileName, toStoredFileName} from '../downloadFile';

const readBytes = (blob: Blob) =>
    new Promise<Uint8Array>((resolve) => {
        const reader = new FileReader();

        reader.onload = () => resolve(new Uint8Array(reader.result as ArrayBuffer));

        reader.readAsArrayBuffer(blob);
    });

const readText = async (blob: Blob) => {
    const bytes = await readBytes(blob);

    return new TextDecoder('utf-8', {ignoreBOM: true}).decode(bytes);
};

describe('toCsv', () => {
    it('writes a header and rows, and quotes only where needed', () => {
        expect(
            toCsv(
                ['Item', 'Price'],
                [
                    ['Desk, white', 12.5],
                    ['He said "no"', -3],
                    ['two\nlines', null],
                    [true, '007'],
                ]
            )
        ).toBe('Item,Price\r\n"Desk, white",12.5\r\n"He said ""no""",-3\r\n"two\nlines",\r\ntrue,007\r\n');
    });

    it.each([
        ['=SUM(A1)', "'=SUM(A1)"],
        ['+x', "'+x"],
        ['-x', "'-x"],
        ['@x', "'@x"],
        ['\tx', "'\tx"],
        ['\rx', '"\'\rx"'],
        ['\nx', '"\'\nx"'],
        ['\uff1d1', "'\uff1d1"],
        ['\uff0b1', "'\uff0b1"],
        ['\uff0d1', "'\uff0d1"],
        ['\uff201', "'\uff201"],
        ['=HYPERLINK("a","b")', '"\'=HYPERLINK(""a"",""b"")"'],
        ['-12,5', '"\'-12,5"'],
        ['-1-1', "'-1-1"],
        ['-0x10', "'-0x10"],
        ['-Infinity', "'-Infinity"],
        ['+385 1 234', "'+385 1 234"],
        ['-5\n', '"\'-5\n"'],
    ])('keeps a spreadsheet from running %j, in cells and headers', (text, field) => {
        expect(toCsv([text], [[text]])).toBe(`${field}\r\n${field}\r\n`);
    });

    it.each([
        ['a;=SUM(A1)', "a;'=SUM(A1)"],
        ['a; =b', "a; '=b"],
        ['a;   @b', "a;   '@b"],
        ['a;-b;+c', "a;'-b;'+c"],
        [';=x', ";'=x"],
        [';;=x', ";;'=x"],
        ['a\t=b', "a\t'=b"],
        ['x\n=y', '"x\n\'=y"'],
        ['x\r=y', '"x\r\'=y"'],
        ['x\r\n=y', '"x\r\n\'=y"'],
        ['=a;=b', "'=a;'=b"],
        ['\t=x', "'\t'=x"],
        ['a;\uff1d1', "a;'\uff1d1"],
        ['a;\uff0b1', "a;'\uff0b1"],
        ['a;\uff0d1', "a;'\uff0d1"],
        ['a;\uff201', "a;'\uff201"],
        ['1;-5-1', "1;'-5-1"],
        ['- a\n- b', '"\'- a\n\'- b"'],
    ])('keeps a spreadsheet from running a part of %j, in cells and headers', (text, field) => {
        expect(toCsv([text], [[text]])).toBe(`${field}\r\n${field}\r\n`);
    });

    it.each([
        ['a;"=SUM(A1);b', '"a;""\'=SUM(A1);b"'],
        ['a; " "=b', '"a; "" ""\'=b"'],
        ['x\n"=y', '"x\n""\'=y"'],
        [' =x', " '=x"],
        ['"=x"', '"""\'=x"""'],
        [' "@x', '" ""\'@x"'],
        [' \uff1d1', " '\uff1d1"],
        [' -5-1', " '-5-1"],
        [' =a; =b', " '=a; '=b"],
        ['\u00a0=x', "\u00a0'=x"],
        ['\ufeff=x', "\ufeff'=x"],
        ['a;\u00a0=x', "a;\u00a0'=x"],
        ['a; \ufeff=x', "a; \ufeff'=x"],
    ])('keeps a spreadsheet from running %j behind quotes and spaces, in cells and headers', (text, field) => {
        expect(toCsv([text], [[text]])).toBe(`${field}\r\n${field}\r\n`);
    });

    it.each([' -5', ' +2.5', ' a', '1;-5', '1; -5;+2.5', 'a;b=c', 'a; b', 'a;', 'a b -c'])(
        'leaves the parts of %j as they are',
        (text) => expect(toCsv([text], [[text]])).toBe(`${text}\r\n${text}\r\n`)
    );

    it.each([
        ['separators', ';'.repeat(1_000_000), ';'.repeat(1_000_000)],
        ['separators before formulas', ';='.repeat(1_000_000), ";'=".repeat(1_000_000)],
        ['spaces before a formula', `;${' '.repeat(1_000_000)}=x`, `;${' '.repeat(1_000_000)}'=x`],
        ['spaces at the start', `${' '.repeat(1_000_000)}=x`, `${' '.repeat(1_000_000)}'=x`],
        ['quotes at the start', `${'"'.repeat(1_000_000)}=x`, `"${'"'.repeat(2_000_000)}'=x"`],
        ['quotes after a separator', `;${'"'.repeat(1_000_000)}=x`, `";${'"'.repeat(2_000_000)}'=x"`],
        ['quotes before other text', `;${'"'.repeat(1_000_000)}x`, `";${'"'.repeat(2_000_000)}x"`],
        ['spaces before other text', `;${' '.repeat(1_000_000)}x`, `;${' '.repeat(1_000_000)}x`],
    ])('reads 1,000,000 %s in a short time', (_, text, field) => {
        const startTime = performance.now();

        const csv = toCsv([text], []);

        expect(performance.now() - startTime).toBeLessThan(5000);
        expect(csv === `${field}\r\n`).toBe(true);
    });

    it.each(['-12.50', '+5', '-.5', '12345678901234567890', '-1e5', 'a=b', ''])('leaves the text %j as it is', (text) =>
        expect(toCsv([text], [[text]])).toBe(`${text}\r\n${text}\r\n`)
    );

    it('reads a long row of digits in a short time', () => {
        const text = `+${'1'.repeat(200_000)}x`;

        const startTime = performance.now();

        expect(toCsv([text], [])).toBe(`'${text}\r\n`);
        expect(performance.now() - startTime).toBeLessThan(5000);
    });

    it('leaves numbers and booleans as they are', () => {
        expect(toCsv(['A', 'B', 'C'], [[-1e-7, -5, false]])).toBe('A,B,C\r\n-1e-7,-5,false\r\n');
    });
});

describe('toDownloadFile', () => {
    it('creates a CSV file with a byte order mark', async () => {
        const {blob, name} = toDownloadFile({columns: ['Item'], fileName: 'requests', rows: [['\u0160kare']]});

        const bytes = await readBytes(blob);

        expect(name).toBe('requests.csv');
        expect(blob.type).toBe('text/csv;charset=utf-8');
        expect([...bytes.slice(0, 3)]).toEqual([0xef, 0xbb, 0xbf]);
        expect(await readText(blob)).toBe('\ufeffItem\r\n\u0160kare\r\n');
    });

    it.each([
        ['notes', 'notes.txt', 'text/plain'],
        ['notes.txt', 'notes.txt', 'text/plain'],
        ['x.JSON', 'x.json', 'application/json'],
        ['x.csv', 'x.csv.txt', 'text/plain'],
        ['x.html', 'x.html.txt', 'text/plain'],
    ])('saves text named %s as %s, unchanged', async (fileName, expectedName, type) => {
        const {blob, name} = toDownloadFile({fileName, text: '=1 "\u20ac"'});

        expect(name).toBe(expectedName);
        expect(blob.type).toBe(type);
        expect(await readText(blob)).toBe('=1 "\u20ac"');
    });

    it('counts bytes and not characters', () => {
        expect(() => toDownloadFile({fileName: 'a', text: '\u20ac'.repeat(2_000_000)})).toThrow(
            DOWNLOAD_TOO_LARGE_MESSAGE
        );
        expect(() => toDownloadFile({fileName: 'a', text: 'a'.repeat(MAXIMUM_DOWNLOAD_BYTES + 1)})).toThrow(
            DOWNLOAD_TOO_LARGE_MESSAGE
        );
        expect(toDownloadFile({fileName: 'a', text: 'a'.repeat(MAXIMUM_DOWNLOAD_BYTES)}).blob.size).toBe(
            MAXIMUM_DOWNLOAD_BYTES
        );
    });

    it('counts the bytes that a CSV adds', () => {
        expect(() => toDownloadFile({columns: ['A'], fileName: 'a', rows: [['"'.repeat(3_000_000)]]})).toThrow(
            DOWNLOAD_TOO_LARGE_MESSAGE
        );
    });
});

describe('toFileName', () => {
    it.each([
        ['requests', 'requests.csv'],
        ['requests.csv', 'requests.csv'],
        ['requests.CSV', 'requests.csv'],
        ['report.exe', 'report.exe.csv'],
        ['a/b\\c:d*e?f"g<h>i|j', 'a_b_c_d_e_f_g_h_i_j.csv'],
        ['a\u0000b\nc\u007fd\u0085e', 'abcde.csv'],
        ['a\u200e\u200f\u202a\u202b\u202c\u202d\u202e\u2066\u2067\u2068\u2069b', 'ab.csv'],
        ['a\u061c\u200b\u2028\u2029\ufeffb', 'ab.csv'],
        ['..hidden', 'hidden.csv'],
        [' .hidden', 'hidden.csv'],
        ['. . hidden', 'hidden.csv'],
        ['  requests', 'requests.csv'],
        ['\u200e..hidden', 'hidden.csv'],
        ['../../etc', '_.._etc.csv'],
        ['requests. . ', 'requests.csv'],
        ['requests.csv. ', 'requests.csv'],
        ['requests .csv', 'requests.csv'],
        ['', 'download.csv'],
        [' . ', 'download.csv'],
        ['.csv', 'download.csv'],
        ['\u202e', 'download.csv'],
        ['\ud83d', 'download.csv'],
        ['a\udc00', 'a.csv'],
        ['\ud83d\ude00', '\ud83d\ude00.csv'],
    ])('turns %j into %j', (name, fileName) => {
        expect(toFileName(name, 'csv')).toBe(fileName);
    });

    it('limits a name with its ending to 100 characters', () => {
        expect(toFileName('a'.repeat(200), 'csv')).toBe(`${'a'.repeat(96)}.csv`);
        expect(toFileName(`${'a'.repeat(200)}.json`, 'json')).toBe(`${'a'.repeat(95)}.json`);
        expect(toFileName(`${'a'.repeat(90)}${' '.repeat(20)}b`, 'csv')).toBe(`${'a'.repeat(90)}.csv`);
    });

    it('never cuts a surrogate pair in half', () => {
        expect(toFileName(`${'a'.repeat(95)}\ud83d\ude00`, 'csv')).toBe(`${'a'.repeat(95)}.csv`);
        expect(toFileName(`${'a'.repeat(94)}\ud83d\ude00`, 'csv')).toBe(`${'a'.repeat(94)}\ud83d\ude00.csv`);
    });
});

describe('toStoredFileName', () => {
    it.each([
        ['report.pdf', 'report.pdf'],
        ['Report.PDF', 'Report.PDF'],
        ['backup.tar.gz', 'backup.tar.gz'],
        ['README', 'README'],
        ['\u017daba 1 \u00fc.png', '\u017daba 1 \u00fc.png'],
        ['\ud83d\ude00.png', '\ud83d\ude00.png'],
        ['photo.jpg\u202egnp.exe', 'photo.jpggnp.exe'],
        ['a\u0000b\nc\u007fd\u0085e.pdf', 'abcde.pdf'],
        ['a\u200b\u200e\u200f\u061c\u2028\u2029\u2066\u2069\ufeffb.pdf', 'ab.pdf'],
        ['../x', '_x'],
        ['..\\..\\x.pdf', '_.._x.pdf'],
        ['/etc/passwd', '_etc_passwd'],
        ['C:\\Windows\\x.dll', 'C__Windows_x.dll'],
        ['a.txt:evil.exe', 'a.txt_evil.exe'],
        ['a*b?c"d<e>f|g.pdf', 'a_b_c_d_e_f_g.pdf'],
        ['report.pdf. . ', 'report.pdf'],
        ['.htaccess', 'htaccess'],
        ['CON', '_CON'],
        ['con.pdf', '_con.pdf'],
        ['nul.tar.gz', '_nul.tar.gz'],
        ['Aux .txt', '_Aux .txt'],
        ['COM1.pdf', '_COM1.pdf'],
        ['lpt\u00b9.pdf', '_lpt\u00b9.pdf'],
        ['CONIN$', '_CONIN$'],
        ['C\u200bON', '_CON'],
        [' ..CON. ', '_CON'],
        ['console.log', 'console.log'],
        ['com10.pdf', 'com10.pdf'],
        ['', 'download'],
        ['...', 'download'],
        [' . . ', 'download'],
        ['\u202e', 'download'],
        ['\ud83d', 'download'],
    ])('turns %j into %j', (name, fileName) => {
        expect(toStoredFileName(name)).toBe(fileName);
    });

    it('keeps the ending when it cuts a long name to 100 characters', () => {
        expect(toStoredFileName(`${'a'.repeat(200)}.pdf`)).toBe(`${'a'.repeat(96)}.pdf`);
        expect(toStoredFileName('a'.repeat(200))).toBe('a'.repeat(100));
        expect(toStoredFileName(`${'a'.repeat(96)}.pdf`)).toBe(`${'a'.repeat(96)}.pdf`);
        expect(toStoredFileName(`${'a'.repeat(95)} ${'b'.repeat(20)}.pdf`)).toBe(`${'a'.repeat(95)}.pdf`);
        expect(toStoredFileName(`CON${' '.repeat(200)}.pdf`)).toBe('_CON .pdf');
    });

    it.each([
        [`CON${' '.repeat(100)}b.pdf`, 'CON b.pdf'],
        [`CON${' '.repeat(100)}b`, 'CON b'],
        [`CON.${'a'.repeat(92)}.pdf`, `_CON.${'a'.repeat(91)}.pdf`],
        [`CON.${'a'.repeat(200)}.pdf`, `_CON.${'a'.repeat(91)}.pdf`],
        [`CON.${'a'.repeat(200)}`, `CON_${'a'.repeat(96)}`],
    ])('looks for a reserved name after the cut and stays within 100 characters: %j', (name, fileName) => {
        expect(toStoredFileName(name)).toBe(fileName);
        expect(fileName.length).toBeLessThanOrEqual(100);
    });

    it.each([
        ['Japanese', `${'\u3042'.repeat(150)}.pdf`, `${'\u3042'.repeat(78)}.pdf`],
        ['Thai', '\u0e01'.repeat(100), '\u0e01'.repeat(80)],
        ['emoji', `a${'\ud83d\ude00'.repeat(60)}`, `a${'\ud83d\ude00'.repeat(49)}`],
        [
            'a Japanese ending',
            `${'\u3042'.repeat(90)}.${'\u3044'.repeat(20)}`,
            `${'\u3042'.repeat(59)}.${'\u3044'.repeat(20)}`,
        ],
        ['80 Thai characters', '\u0e01'.repeat(80), '\u0e01'.repeat(80)],
    ])('limits a name to 240 bytes and never splits a character: %s', (_, name, fileName) => {
        expect(toStoredFileName(name)).toBe(fileName);
        expect(new TextEncoder().encode(fileName).length).toBeLessThanOrEqual(240);
    });

    it.each([
        ['ph\u00adoto\u2060.p\u00addf', 'photo.pdf'],
        ['a\u{e0041}\u{e007f}\u{e0001}b.pdf', 'ab.pdf'],
        ['a\u115f\u1160\u3164\uffa0b.pdf', 'ab.pdf'],
        ['photo.jpg\u00a0\u2003 \u3000\u202f.exe', 'photo.jpg .exe'],
        ['a \u200b b.pdf', 'a b.pdf'],
        ['\u3000a.pdf\u00a0', 'a.pdf'],
        [
            '\u0645\u06cc\u200c\u062e\u0648\u0627\u0647\u0645.pdf',
            '\u0645\u06cc\u200c\u062e\u0648\u0627\u0647\u0645.pdf',
        ],
        ['\ud83d\udc68\u200d\ud83d\udcbb.png', '\ud83d\udc68\u200d\ud83d\udcbb.png'],
        ['\u200d\u200c', 'download'],
        ['\u3164\u00ad', 'download'],
        ['\ufe0f\u2800', 'download'],
        ['\u00a0\u3000', 'download'],
        ['\u200d.pdf', 'pdf'],
    ])('leaves nothing hidden in %j', (name, fileName) => {
        expect(toStoredFileName(name)).toBe(fileName);
    });

    it('never makes a new ending when it cuts a long name', () => {
        expect(toStoredFileName(`${'a'.repeat(96)}.exe${'b'.repeat(100)}`)).toBe(`${'a'.repeat(96)}_exe`);
        expect(toStoredFileName(`${'a'.repeat(96)}.exe.${'b'.repeat(100)}`)).toBe(`${'a'.repeat(96)}_exe`);
        expect(toStoredFileName(`${'a'.repeat(92)}.exe${'b'.repeat(100)}.pdf`)).toBe(`${'a'.repeat(92)}.exe.pdf`);
    });

    it('never cuts a surrogate pair in half', () => {
        expect(toStoredFileName(`${'a'.repeat(95)}\ud83d\ude00.pdf`)).toBe(`${'a'.repeat(95)}.pdf`);
        expect(toStoredFileName(`${'a'.repeat(99)}\ud83d\ude00`)).toBe('a'.repeat(99));
    });
});

describe('saveFile', () => {
    let clickedLinks: {download: string; href: string}[];
    let createObjectURL: ReturnType<typeof vi.fn<(blob: Blob) => string>>;
    let revokeObjectURL: ReturnType<typeof vi.fn<(address: string) => void>>;

    beforeEach(() => {
        vi.useFakeTimers();

        clickedLinks = [];
        createObjectURL = vi.fn<(blob: Blob) => string>(() => 'blob:file');
        revokeObjectURL = vi.fn<(address: string) => void>();

        vi.stubGlobal('URL', Object.assign(class extends URL {}, {createObjectURL, revokeObjectURL}));
        vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
            clickedLinks.push({download: this.download, href: this.href});
        });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        vi.useRealTimers();
    });

    it('clicks a link to the file once and releases its address after 60 seconds', () => {
        const blob = new Blob(['a']);

        saveFile({blob, name: 'requests.csv'});

        expect(createObjectURL.mock.calls).toEqual([[blob]]);
        expect(clickedLinks).toEqual([{download: 'requests.csv', href: 'blob:file'}]);

        vi.advanceTimersByTime(59_999);

        expect(revokeObjectURL).not.toHaveBeenCalled();

        vi.advanceTimersByTime(1);

        expect(revokeObjectURL.mock.calls).toEqual([['blob:file']]);
    });
});
