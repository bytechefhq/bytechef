import {fireEvent, waitFor} from '@testing-library/dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {startFrameRuntime} from '../../frame/tests/testFrameRuntime';
import {installTestPictures} from '../../frame/tests/testPictures';
import {stopTestRuntime} from './testRuntime';

vi.mock('../../frame/personEvents', () => ({isPersonEvent: () => true}));

const startIcon = (props: string, hasIcon: boolean) =>
    startFrameRuntime(
        `
        import {useState} from 'react';
        import {AppIcon, Button} from '@bytechef/app';

        export default function App() {
            const [count, setCount] = useState(0);

            return (
                <main>
                    <h1><AppIcon ${props} /> Requests</h1>
                    <Button onClick={() => setCount(count + 1)}>Next</Button>
                    <output>{count}</output>
                </main>
            );
        }
        `,
        undefined,
        hasIcon
    );

describe('AppIcon', () => {
    let observedView: ReturnType<typeof installTestPictures>;

    beforeEach(() => {
        observedView = installTestPictures();
    });

    afterEach(async () => {
        await stopTestRuntime();

        vi.unstubAllGlobals();
    });

    it.each([
        ['', 'icon-small'],
        ['size="small"', 'icon-small'],
        ['size="medium"', 'icon-medium'],
        ['size="large"', 'icon-large'],
        ['size="huge"', 'icon-small'],
        ['size={null}', 'icon-small'],
        ['size={64}', 'icon-small'],
        ["size={['large']}", 'icon-small'],
    ])('asks for the icon with %j', async (props, className) => {
        const {fileMessages, getErrors, refusals, root} = await startIcon(props, true);

        const icon = root.querySelector('h1 > .icon')!;

        observedView.see(icon);

        expect(icon).toHaveClass(className);
        expect(icon).toHaveAttribute('aria-hidden', 'true');
        expect(fileMessages).toEqual([{kind: 'loadIcon', requestId: 0, version: 1}]);
        expect([...getErrors(), ...refusals]).toEqual([]);
    });

    it.each(['', 'size="large"', 'size="huge"'])('draws no element without an icon with %j', async (props) => {
        const {fileMessages, getErrors, refusals, root, screen} = await startIcon(props, false);

        expect(root.querySelector('h1')!.childElementCount).toBe(0);

        fireEvent.click(screen.getByRole('button', {name: 'Next'}));

        await waitFor(() => expect(root.querySelector('output')).toHaveTextContent('1'));

        expect(root.querySelector('h1')!.childElementCount).toBe(0);
        expect(fileMessages).toEqual([]);
        expect([...getErrors(), ...refusals]).toEqual([]);
    });
});
