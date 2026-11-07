import {render, screen} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import CodeView from '../CodeView';

describe('CodeView', () => {
    it('renders the file name and the highlighted source', () => {
        const {container} = render(
            <CodeView data={{language: 'json', name: 'sample.json', source: '{"hello": "world"}'}} />
        );

        expect(screen.getByText('sample.json')).toBeInTheDocument();
        expect(container.querySelector('code')?.textContent).toBe('{"hello": "world"}');
        expect(container.querySelector('.hljs-attr')?.textContent).toBe('"hello"');
    });

    it('detects the language when none is given', () => {
        const {container} = render(<CodeView data={{source: 'function hello() {\n    return "world";\n}\n'}} />);

        expect(container.querySelector('code')?.textContent).toBe('function hello() {\n    return "world";\n}\n');
        expect(container.querySelector('.hljs-keyword')).not.toBeNull();
    });

    it('escapes markup in the source', () => {
        const {container} = render(<CodeView data={{language: 'plaintext', source: '<script>alert(1)</script>'}} />);

        expect(container.querySelector('script')).toBeNull();
        expect(container.querySelector('code')?.textContent).toBe('<script>alert(1)</script>');
    });
});
