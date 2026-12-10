#!/usr/bin/env node
// MCP server for the shop's local Docker test environment. Read-only: it lists the
// containers, runs read-only SQL in the Postgres container and reads container logs.
// It talks to the local Docker daemon only; it needs no secrets and no cloud access.
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { z } from 'zod';
import { containerFor, filterLines, listContainers, logArgs, runCommand } from './docker.js';
import { checkReadOnlyQuery, limitRows, psqlArgs } from './sql-guard.js';

const DB_SERVICE = process.env.TEST_ENV_DB_SERVICE ?? 'postgres';
const DB_USER = process.env.TEST_ENV_DB_USER ?? 'app';
const DB_NAME = process.env.TEST_ENV_DB_NAME ?? 'app';

const environment = z
  .enum(['real', 'stub'])
  .default('real')
  .describe("Which local stack: 'real' (project my-shop-real, real external-system simulators) or 'stub' (my-shop-stub)");

type ToolResult = { content: { type: 'text'; text: string }[]; isError?: boolean };

function text(value: string): ToolResult {
  return { content: [{ type: 'text', text: value }] };
}

async function guarded(action: () => Promise<string>): Promise<ToolResult> {
  try {
    return text(await action());
  } catch (error) {
    return { ...text(error instanceof Error ? error.message : String(error)), isError: true };
  }
}

const server = new McpServer({ name: 'shop-test-env', version: '0.1.0' });

server.registerTool(
  'list_containers',
  {
    title: 'List test environment containers',
    description: 'Lists the containers of a local shop stack with their compose service, state and status. Use it first to see which services you can read logs from.',
    inputSchema: { environment },
  },
  async ({ environment: env }) =>
    guarded(async () => {
      const containers = await listContainers(env);
      if (containers.length === 0) return `No containers in the '${env}' environment. Start it with \`gh optivem system start\` or \`./run-local.sh\`.`;
      return containers.map((c) => `${c.service}\t${c.state}\t${c.status}\t(${c.name})`).join('\n');
    }),
);

server.registerTool(
  'query_test_data',
  {
    title: 'Query test data (read-only)',
    description:
      'Runs one read-only SQL statement (SELECT, WITH, EXPLAIN, SHOW, TABLE or VALUES) against the Postgres database of a local shop stack and returns CSV. ' +
      'It runs in a read-only transaction with a 10 s timeout; writes are rejected. ' +
      "To see the tables: SELECT table_schema, table_name FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog', 'information_schema').",
    inputSchema: {
      sql: z.string().describe('One read-only SQL statement, without psql backslash commands'),
      environment,
      maxRows: z.number().int().min(1).max(1000).default(200).describe('Most rows to return'),
    },
  },
  async ({ sql, environment: env, maxRows }) =>
    guarded(async () => {
      const statement = checkReadOnlyQuery(sql);
      const container = await containerFor(env, DB_SERVICE);
      const result = await runCommand('docker', psqlArgs({ container: container.name, user: DB_USER, database: DB_NAME }, statement));
      if (result.code !== 0) throw new Error(`The query failed: ${result.stderr.trim() || result.stdout.trim()}`);
      const { text: rows, truncated } = limitRows(result.stdout, maxRows);
      return truncated ? `${rows}\n(truncated to ${maxRows} rows)` : rows || '(no rows)';
    }),
);

server.registerTool(
  'fetch_logs',
  {
    title: 'Fetch recent application logs',
    description:
      'Returns the recent log lines (stdout and stderr, with timestamps, oldest first) of one service of a local shop stack, ' +
      'e.g. backend, frontend or system (monolith), external-system-simulators, keycloak. Optionally only the lines that contain a text.',
    inputSchema: {
      service: z.string().describe('The compose service, as list_containers shows it'),
      environment,
      tail: z.number().int().min(1).max(5000).default(200).describe('How many of the last lines to read'),
      since: z.string().optional().describe('Only lines newer than this: a duration such as 10m or 2h, or an ISO date'),
      contains: z.string().optional().describe('Only lines that contain this text, ignoring case, e.g. an order number or "error"'),
    },
  },
  async ({ service, environment: env, tail, since, contains }) =>
    guarded(async () => {
      const container = await containerFor(env, service);
      const result = await runCommand('docker', logArgs(container.name, tail, since));
      if (result.code !== 0) throw new Error(`docker logs failed: ${result.stderr.trim()}`);
      const lines = filterLines(`${result.stdout}\n${result.stderr}`, contains).sort();
      return lines.length > 0 ? lines.join('\n') : '(no matching log lines)';
    }),
);

await server.connect(new StdioServerTransport());
