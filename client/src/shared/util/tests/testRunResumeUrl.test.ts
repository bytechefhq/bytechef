import {describe, expect, it} from 'vitest';

import {isTestRunResumeUrl, isTestRunStopUrl} from '../testRunResumeUrl';

describe('isTestRunResumeUrl', () => {
    it.each([
        '/api/platform/internal/ai-agent-tests/42/resume',
        '/api/platform/internal/workflow-tests/42/resume',
        'https://api.example.com/base/api/platform/internal/workflow-tests/42/resume',
        'http://localhost/api/platform/internal/ai-agent-tests/42/resume?attempt=1',
    ])('matches %s', (url) => {
        expect(isTestRunResumeUrl(url)).toBe(true);
    });

    it.each([
        '/api/platform/internal/ai-agent-tests',
        '/api/platform/internal/ai-agent-tests/42/stop',
        '/api/platform/internal/workflow-tests/42/attach',
        '/api/platform/internal/workflow-tests/resume',
        '/api/platform/internal/workflow-tests/42/resume/other',
        '/api/platform/internal/workflow-tests/42/resumes',
        '/api/platform/internal/jobs/42/resume',
        '/api/platform/internal/jobs?next=/workflow-tests/42/resume',
        '/api/platform/workflow-tests/42/resume',
        '/job/resume/abc123',
    ])('does not match %s', (url) => {
        expect(isTestRunResumeUrl(url)).toBe(false);
    });
});

describe('isTestRunStopUrl', () => {
    it.each([
        '/api/platform/internal/ai-agent-tests/42/stop',
        'http://localhost/api/platform/internal/workflow-tests/42/stop?attempt=1',
    ])('matches %s', (url) => {
        expect(isTestRunStopUrl(url)).toBe(true);
    });

    it.each(['/api/platform/internal/workflow-tests/42/resume', '/api/platform/internal/jobs/42/stop'])(
        'does not match %s',
        (url) => {
            expect(isTestRunStopUrl(url)).toBe(false);
        }
    );
});
