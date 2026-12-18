import {type ServerResponse, createServer} from 'node:http';

export const SCRIPTED_EMBEDDING_MODEL_NAME = 'scripted-embedding:latest';

const DEFAULT_PORT = 11939;

const DIMENSIONS = 1536;

interface EmbedRequestI {
    input: string | string[];
}

function toBucket(word: string): number {
    let hash = 7;

    for (const character of word) {
        hash = (hash * 31 + character.charCodeAt(0)) >>> 0;
    }

    return hash % DIMENSIONS;
}

function embedText(text: string): number[] {
    const vector = new Array<number>(DIMENSIONS).fill(0);

    const words = text
        .replace(/([a-z])([A-Z])/g, '$1 $2')
        .toLowerCase()
        .split(/[^a-z0-9]+/)
        .filter(Boolean);

    for (const word of words) {
        vector[toBucket(word)] += 1;
    }

    const length = Math.hypot(...vector) || 1;

    return vector.map((value) => value / length);
}

export function answerEmbed({input}: EmbedRequestI, serverResponse: ServerResponse): void {
    serverResponse.setHeader('Content-Type', 'application/json');

    serverResponse.end(
        JSON.stringify({
            embeddings: [input].flat().map(embedText),
            load_duration: 1,
            model: SCRIPTED_EMBEDDING_MODEL_NAME,
            prompt_eval_count: 1,
            total_duration: 1,
        })
    );
}

function startEmbeddingServer(port: number): void {
    const server = createServer((incomingMessage, serverResponse) => {
        const bodyChunks: Buffer[] = [];

        incomingMessage.on('data', (bodyChunk: Buffer) => bodyChunks.push(bodyChunk));

        incomingMessage.on('end', () => {
            if (incomingMessage.url === '/api/embed') {
                answerEmbed(JSON.parse(Buffer.concat(bodyChunks).toString('utf8')), serverResponse);

                return;
            }

            serverResponse.writeHead(404);

            serverResponse.end();
        });
    });

    server.listen(port, '127.0.0.1', () => console.log(`Embeddings on http://127.0.0.1:${port}`));
}

if (process.argv[1]?.endsWith('scriptedEmbeddings.ts')) {
    startEmbeddingServer(Number(process.argv[2] ?? DEFAULT_PORT));
}
