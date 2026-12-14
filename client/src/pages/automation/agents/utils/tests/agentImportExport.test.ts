import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import exportAgent from '../agentImportExport';

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: vi.fn(),
}));

const exportJson = '{"title":"Refund Agent"}';

let clickedLinks: HTMLAnchorElement[];

beforeEach(() => {
    clickedLinks = [];

    vi.mocked(fetcher).mockReturnValue(() => Promise.resolve({exportAiAgent: exportJson}) as never);

    URL.createObjectURL = vi.fn(() => 'blob:agent');
    URL.revokeObjectURL = vi.fn();

    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
        clickedLinks.push(this);
    });
});

afterEach(() => {
    vi.restoreAllMocks();
});

describe('exportAgent', () => {
    it('downloads the exported JSON under a file named after the agent and releases the object URL', async () => {
        await exportAgent('42', 'Refund Agent');

        expect(fetcher).toHaveBeenCalledWith(expect.anything(), {id: '42'});
        expect(clickedLinks).toHaveLength(1);
        expect(clickedLinks[0].download).toBe('refund-agent.json');
        expect(clickedLinks[0].href).toBe('blob:agent');

        const [blob] = vi.mocked(URL.createObjectURL).mock.calls[0] as [Blob];

        expect(blob.type).toBe('application/json');
        expect(await blob.text()).toBe(exportJson);
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:agent');
    });

    it.each([
        ['  Refund   Agent!!  ', 'refund-agent'],
        ['--Refund--', 'refund'],
        ['Agent v2.0', 'agent-v2-0'],
        ['Žgance & Čevapi', 'gance-evapi'],
        ['!!!', 'agent'],
        ['', 'agent'],
        [`${'-'.repeat(5000)}a`, 'a'],
    ])('names the file for the title %j as %j', async (title, slug) => {
        await exportAgent('1', title);

        expect(clickedLinks[0].download).toBe(`${slug}.json`);
    });

    it('propagates a failed export without downloading anything', async () => {
        vi.mocked(fetcher).mockReturnValue(() => Promise.reject(new Error('Export failed')) as never);

        await expect(exportAgent('1', 'Refund Agent')).rejects.toThrow('Export failed');

        expect(clickedLinks).toHaveLength(0);
    });
});
