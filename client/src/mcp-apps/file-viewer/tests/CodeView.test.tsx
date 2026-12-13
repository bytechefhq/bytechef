import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import CodeView from '../CodeView';
import {extractFileData} from '../extractFileData';

describe('extractFileData', () => {
    it('maps the mime type to a highlight language', () => {
        expect(extractFileData({content: '{}', mimeType: 'application/json', name: 'a.json'})).toEqual({
            language: 'json',
            name: 'a.json',
            source: '{}',
        });
        expect(extractFileData({content: 'x', mimeType: 'application/octet-stream'})).toEqual({
            language: undefined,
            name: undefined,
            source: 'x',
        });
    });

    it('rejects content without a text body', () => {
        expect(extractFileData(undefined)).toBeUndefined();
        expect(extractFileData({name: 'a.txt'})).toBeUndefined();
    });
});

describe('CodeView', () => {
    it('renders the file name and the highlighted source', () => {
        const {container} = render(
            <CodeView data={{language: 'json', name: 'sample.json', source: '{"hello": "world"}'}} />
        );

        expect(screen.getByText('sample.json')).toBeInTheDocument();
        expect(container.querySelector('code')?.textContent).toBe('{"hello": "world"}');
        expect(container.querySelector('.hljs-attr')?.textContent).toBe('"hello"');
    });

    it('escapes markup in the source', () => {
        const {container} = render(<CodeView data={{language: 'plaintext', source: '<script>alert(1)</script>'}} />);

        expect(container.querySelector('script')).toBeNull();
        expect(container.querySelector('code')?.textContent).toBe('<script>alert(1)</script>');
    });
});
