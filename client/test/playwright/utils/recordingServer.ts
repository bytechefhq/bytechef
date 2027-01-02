import {type IncomingMessage, createServer} from 'node:http';
import {type AddressInfo, type Socket} from 'node:net';

export interface RecordingServerI {
    close: () => Promise<void>;
    countConnections: () => number;
    origin: string;
    paths: string[];
}

export async function startRecordingServer(): Promise<RecordingServerI> {
    const paths: string[] = [];
    const sockets = new Set<Socket>();

    let connectionCount = 0;

    const record = ({url = ''}: IncomingMessage) => paths.push(url);

    const server = createServer((incomingMessage, serverResponse) => {
        record(incomingMessage);

        serverResponse.writeHead(200, {'Access-Control-Allow-Origin': '*', 'Content-Type': 'text/javascript'});

        serverResponse.end('');
    });

    server.on('connection', (socket: Socket) => {
        connectionCount++;

        sockets.add(socket);

        socket.on('close', () => sockets.delete(socket));
    });

    for (const eventName of ['connect', 'upgrade']) {
        server.on(eventName, (incomingMessage: IncomingMessage, socket: Socket) => {
            record(incomingMessage);

            socket.destroy();
        });
    }

    await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));

    const {port} = server.address() as AddressInfo;

    return {
        close: () =>
            new Promise<void>((resolve) => {
                for (const socket of sockets) {
                    socket.destroy();
                }

                server.close(() => resolve());
            }),
        countConnections: () => connectionCount,
        origin: `127.0.0.1:${port}`,
        paths,
    };
}
