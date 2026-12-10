// Read-only guard for the query tool. Three layers, so no single one has to be perfect:
// 1. the statement must be one read statement (SELECT, WITH, EXPLAIN, SHOW, TABLE, VALUES), no semicolons;
// 2. it runs inside BEGIN TRANSACTION READ ONLY ... ROLLBACK;
// 3. the session defaults to read-only transactions with a statement timeout (PGOPTIONS).
// Each statement goes to psql with -c, which sends it to the server as is (no psql meta-commands).

const READ_STATEMENT = /^(select|with|explain|show|table|values)\b/i;

export const PG_OPTIONS = '-c default_transaction_read_only=on -c statement_timeout=10000';

export class QueryRejected extends Error {}

/** Returns the statement without trailing semicolons, or throws QueryRejected. */
export function checkReadOnlyQuery(sql: string): string {
  const statement = sql.trim().replace(/;+\s*$/, '').trim();
  if (statement === '') throw new QueryRejected('The query is empty.');
  if (!READ_STATEMENT.test(statement)) {
    throw new QueryRejected('Only read statements are allowed: SELECT, WITH, EXPLAIN, SHOW, TABLE or VALUES (no leading comments).');
  }
  if (statement.includes(';')) throw new QueryRejected('Send one statement at a time, without semicolons.');
  return statement;
}

export interface DatabaseTarget {
  container: string;
  user: string;
  database: string;
}

/** The `docker` arguments that run one read-only statement through psql inside the database container, as CSV. */
export function psqlArgs(target: DatabaseTarget, statement: string): string[] {
  return [
    'exec',
    '-e',
    `PGOPTIONS=${PG_OPTIONS}`,
    target.container,
    'psql',
    '-X',
    '-q',
    '--csv',
    '-v',
    'ON_ERROR_STOP=1',
    '-U',
    target.user,
    '-d',
    target.database,
    '-c',
    'BEGIN TRANSACTION READ ONLY',
    '-c',
    statement,
    '-c',
    'ROLLBACK',
  ];
}

/** Keeps the header and at most `maxRows` rows of CSV output (one row per line). */
export function limitRows(csv: string, maxRows: number): { text: string; truncated: boolean } {
  const lines = csv.replace(/\r\n/g, '\n').replace(/\n$/, '').split('\n');
  if (lines.length - 1 <= maxRows) return { text: lines.join('\n'), truncated: false };
  return { text: lines.slice(0, maxRows + 1).join('\n'), truncated: true };
}
