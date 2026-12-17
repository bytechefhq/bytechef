import {act, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ComponentImage from '../ComponentImage';

class FakeImage {
    static instances: FakeImage[] = [];

    onerror: (() => void) | null = null;
    onload: (() => void) | null = null;
    src = '';

    constructor() {
        FakeImage.instances.push(this);
    }
}

function getLastImage() {
    return FakeImage.instances[FakeImage.instances.length - 1];
}

describe('ComponentImage', () => {
    beforeEach(() => {
        FakeImage.instances = [];

        vi.stubGlobal('Image', FakeImage);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('shows a spinner while the icon loads', () => {
        const {container} = render(<ComponentImage alt="Slack" src="https://icons.test/slack.svg" />);

        expect(container.querySelector('svg.animate-spin')).not.toBeNull();
        expect(screen.queryByRole('img')).toBeNull();
        expect(getLastImage().src).toBe('https://icons.test/slack.svg');
    });

    it('shows the icon once it has loaded', () => {
        render(<ComponentImage alt="Slack" className="rounded" size={24} src="https://icons.test/slack.svg" />);

        act(() => getLastImage().onload?.());

        const image = screen.getByRole('img', {name: 'Slack'});

        expect(image).toHaveAttribute('src', 'https://icons.test/slack.svg');
        expect(image).toHaveAttribute('width', '24');
        expect(image).toHaveAttribute('height', '24');
        expect(image).toHaveClass('rounded');
    });

    it('shows the fallback icon when the icon fails to load', () => {
        const {container} = render(<ComponentImage alt="Slack" src="https://icons.test/missing.svg" />);

        act(() => getLastImage().onerror?.());

        expect(screen.queryByRole('img')).toBeNull();
        expect(container.querySelector('svg.animate-spin')).toBeNull();
        expect(container.querySelector('svg[aria-hidden="true"]')).not.toBeNull();
    });

    it('ignores a load or error that finishes after unmount', () => {
        const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => undefined);

        const {unmount} = render(<ComponentImage alt="Slack" src="https://icons.test/slack.svg" />);

        const image = getLastImage();

        unmount();

        act(() => {
            image.onload?.();
            image.onerror?.();
        });

        expect(consoleErrorSpy).not.toHaveBeenCalled();

        consoleErrorSpy.mockRestore();
    });

    it('loads the new icon when the source changes', () => {
        const {container, rerender} = render(<ComponentImage alt="Slack" src="https://icons.test/slack.svg" />);

        const firstImage = getLastImage();

        act(() => firstImage.onload?.());

        expect(screen.getByRole('img', {name: 'Slack'})).toBeInTheDocument();

        rerender(<ComponentImage alt="Gmail" src="https://icons.test/gmail.svg" />);

        expect(container.querySelector('svg.animate-spin')).not.toBeNull();
        expect(getLastImage()).not.toBe(firstImage);
        expect(getLastImage().src).toBe('https://icons.test/gmail.svg');

        act(() => firstImage.onerror?.());

        expect(container.querySelector('svg.animate-spin')).not.toBeNull();

        act(() => getLastImage().onload?.());

        expect(screen.getByRole('img', {name: 'Gmail'})).toHaveAttribute('src', 'https://icons.test/gmail.svg');
    });
});
