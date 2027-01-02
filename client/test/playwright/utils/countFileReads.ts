import {type Page} from '@playwright/test';

type CountingWindowType = Window & {highestFileReads?: number};

export async function countFileReads(page: Page, address: RegExp) {
    await page.addInitScript((addressSource) => {
        const countingWindow = window as CountingWindowType;
        const originalFetch = window.fetch;
        const pattern = new RegExp(addressSource);
        const runningReads = new Set<object>();

        countingWindow.highestFileReads = 0;

        window.fetch = async (input, init) => {
            if (!pattern.test(input instanceof Request ? input.url : String(input))) {
                return originalFetch(input, init);
            }

            const read = {};

            const end = () => runningReads.delete(read);

            runningReads.add(read);

            countingWindow.highestFileReads = Math.max(countingWindow.highestFileReads!, runningReads.size);

            init?.signal?.addEventListener('abort', end, {once: true});

            try {
                const response = await originalFetch(input, init);

                if (!response.ok || !response.body) {
                    end();

                    return response;
                }

                const {body} = response;
                const getReader = body.getReader.bind(body) as () => ReadableStreamDefaultReader<Uint8Array>;

                const getCountedReader = () => {
                    const reader = getReader();

                    const cancelReader = reader.cancel.bind(reader);
                    const readChunk = reader.read.bind(reader);

                    reader.cancel = (reason) => {
                        end();

                        return cancelReader(reason);
                    };

                    reader.read = async () => {
                        try {
                            const chunk = await readChunk();

                            if (chunk.done) {
                                end();
                            }

                            return chunk;
                        } catch (error) {
                            end();

                            throw error;
                        }
                    };

                    return reader;
                };

                Object.defineProperty(response, 'body', {value: body});
                Object.defineProperty(body, 'getReader', {value: getCountedReader});

                return response;
            } catch (error) {
                end();

                throw error;
            }
        };
    }, address.source);

    return () => page.evaluate(() => (window as CountingWindowType).highestFileReads ?? 0);
}
