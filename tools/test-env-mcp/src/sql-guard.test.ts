import { test } from 'node:test';
import assert from 'node:assert/strict';
import { checkReadOnlyQuery, limitRows, PG_OPTIONS, psqlArgs, QueryRejected } from './sql-guard.js';

test('accepts read statements and drops trailing semicolons', () => {
  assert.equal(checkReadOnlyQuery('  SELECT * FROM orders;  '), 'SELECT * FROM orders');
  assert.equal(checkReadOnlyQuery('with x as (select 1) select * from x'), 'with x as (select 1) select * from x');
  assert.equal(checkReadOnlyQuery('EXPLAIN SELECT 1'), 'EXPLAIN SELECT 1');
});

test('rejects writes, DDL, session changes and psql meta-commands', () => {
  for (const sql of ['DELETE FROM orders', 'update orders set status = 1', 'DROP TABLE orders', 'SET default_transaction_read_only = off', '\\! ls', 'COPY orders TO PROGRAM \'ls\'', '-- note\nSELECT 1', '']) {
    assert.throws(() => checkReadOnlyQuery(sql), QueryRejected, sql);
  }
});

test('rejects a second statement', () => {
  assert.throws(() => checkReadOnlyQuery('SELECT 1; DELETE FROM orders'), QueryRejected);
});

test('runs the statement in a read-only transaction with read-only session defaults', () => {
  const args = psqlArgs({ container: 'my-shop-real-postgres-1', user: 'app', database: 'app' }, 'SELECT 1');
  assert.deepEqual(args.slice(0, 4), ['exec', '-e', `PGOPTIONS=${PG_OPTIONS}`, 'my-shop-real-postgres-1']);
  assert.match(PG_OPTIONS, /default_transaction_read_only=on/);
  assert.deepEqual(args.slice(-6), ['-c', 'BEGIN TRANSACTION READ ONLY', '-c', 'SELECT 1', '-c', 'ROLLBACK']);
});

test('limits the rows but keeps the header', () => {
  assert.deepEqual(limitRows('id\n1\n2\n3\n', 2), { text: 'id\n1\n2', truncated: true });
  assert.deepEqual(limitRows('id\n1\n', 2), { text: 'id\n1', truncated: false });
});
