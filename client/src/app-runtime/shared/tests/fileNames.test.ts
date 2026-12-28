import {describe, expect, it} from 'vitest';

import {toStoredFileName} from '../fileNames';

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
