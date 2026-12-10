import { test } from 'node:test';
import assert from 'node:assert/strict';
import { containerFor, filterLines, logArgs, parseContainers, type Runner } from './docker.js';

const psOutput = 'my-shop-real-postgres-1\tpostgres\trunning\tUp 5 minutes (healthy)\nmy-shop-real-backend-1\tbackend\trunning\tUp 4 minutes\n';
const fakeDocker: Runner = async () => ({ code: 0, stdout: psOutput, stderr: '' });

test('parses docker ps output, sorted by service', () => {
  assert.deepEqual(parseContainers(psOutput).map((c) => c.service), ['backend', 'postgres']);
  assert.equal(parseContainers(psOutput)[1]?.name, 'my-shop-real-postgres-1');
});

test('finds a service container, and names the services when it is missing', async () => {
  assert.equal((await containerFor('real', 'backend', fakeDocker)).name, 'my-shop-real-backend-1');
  await assert.rejects(containerFor('real', 'frontend', fakeDocker), /Services: backend, postgres/);
});

test('says how to start the stack when it is not running', async () => {
  const noContainers: Runner = async () => ({ code: 0, stdout: '', stderr: '' });
  await assert.rejects(containerFor('stub', 'backend', noContainers), /my-shop-stub.*gh optivem system start/);
});

test('fails loudly when docker itself fails', async () => {
  const dockerDown: Runner = async () => ({ code: 1, stdout: '', stderr: 'Cannot connect to the Docker daemon' });
  await assert.rejects(containerFor('real', 'backend', dockerDown), /is Docker running\?.*Cannot connect/);
});

test('builds docker logs arguments and validates them', () => {
  assert.deepEqual(logArgs('c1', 100, '10m'), ['logs', '--timestamps', '--tail', '100', '--since', '10m', 'c1']);
  assert.deepEqual(logArgs('c1', 5), ['logs', '--timestamps', '--tail', '5', 'c1']);
  assert.throws(() => logArgs('c1', 0));
  assert.throws(() => logArgs('c1', 10, '10m; rm -rf /'));
});

test('filters log lines ignoring case', () => {
  assert.deepEqual(filterLines('a ERROR x\nfine\nerror y\n', 'error'), ['a ERROR x', 'error y']);
  assert.equal(filterLines('a\nb\n').length, 2);
});
