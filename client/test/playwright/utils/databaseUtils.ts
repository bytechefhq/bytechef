import {test} from '@playwright/test';
import {execFile} from 'node:child_process';
import {promisify} from 'node:util';

import getRandomString from './getRandomString';

const execFileAsync = promisify(execFile);

export const TEST_DATABASE = {
    database: process.env.PLAYWRIGHT_DB_NAME || 'postgres',
    host: process.env.PLAYWRIGHT_DB_HOST || 'localhost',
    password: process.env.PLAYWRIGHT_DB_PASSWORD || 'postgres',
    port: Number(process.env.PLAYWRIGHT_DB_PORT || '5432'),
    username: process.env.PLAYWRIGHT_DB_USER || 'postgres',
} as const;

export async function executeSql(sql: string, database: string = TEST_DATABASE.database): Promise<string> {
    const {stdout} = await execFileAsync(
        'psql',
        [
            '--host',
            TEST_DATABASE.host,
            '--port',
            String(TEST_DATABASE.port),
            '--username',
            TEST_DATABASE.username,
            '--dbname',
            database,
            '--no-psqlrc',
            '--quiet',
            '--tuples-only',
            '--no-align',
            '--set',
            'ON_ERROR_STOP=1',
            '--command',
            sql,
        ],
        {env: {...process.env, PGPASSWORD: TEST_DATABASE.password}}
    );

    return stdout.trim();
}

export async function queryRows<T = Record<string, unknown>>(sql: string): Promise<T[]> {
    const rows = await executeSql(`SELECT coalesce(json_agg(result), '[]'::json) FROM (${sql}) result`);

    return JSON.parse(rows) as T[];
}

export async function createSchema(): Promise<string> {
    const schema = `e2e_${getRandomString().replace(/[^a-z0-9]/gi, '')}`.slice(0, 24).toLowerCase();

    await executeSql(`CREATE SCHEMA ${schema}`);

    return schema;
}

export async function dropSchema(schema: string): Promise<void> {
    await executeSql(`DROP SCHEMA IF EXISTS ${schema} CASCADE`);
}

export async function skipUnlessDatabaseIsReachable(): Promise<void> {
    const reachable = await executeSql('SELECT 1')
        .then(() => true)
        .catch(() => false);

    test.skip(
        !reachable,
        `psql cannot reach Postgres at ${TEST_DATABASE.host}:${TEST_DATABASE.port} (set PLAYWRIGHT_DB_HOST, ` +
            'PLAYWRIGHT_DB_PORT, PLAYWRIGHT_DB_USER, PLAYWRIGHT_DB_PASSWORD, PLAYWRIGHT_DB_NAME)'
    );
}
