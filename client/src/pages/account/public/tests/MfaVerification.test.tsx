import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, expect, it, vi} from 'vitest';

import MfaVerification from '../MfaVerification';

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
});

const submitWrongCode = async (locked: boolean) => {
    render(<MfaVerification locked={locked} onBack={vi.fn()} onVerify={vi.fn().mockResolvedValue(false)} />);

    await userEvent.type(screen.getByLabelText('MFA verification code'), '123456');
    await userEvent.click(screen.getByText('Verify'));
};

it('should ask to try again after a wrong code', async () => {
    await submitWrongCode(false);

    await waitFor(() => expect(screen.getByText('Invalid code. Please try again.')).toBeInTheDocument());
});

it('should tell the user to wait when verification is locked', async () => {
    await submitWrongCode(true);

    await waitFor(() =>
        expect(screen.getByText('Too many failed attempts. Please try again later.')).toBeInTheDocument()
    );

    expect(screen.queryByText('Invalid code. Please try again.')).not.toBeInTheDocument();
});
