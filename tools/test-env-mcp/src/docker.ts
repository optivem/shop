import { spawn } from 'node:child_process';

/** The Docker Compose projects of the local stacks (`gh optivem system start`, `./run-local.sh`). */
export const ENVIRONMENTS = { real: 'my-shop-real', stub: 'my-shop-stub' } as const;
export type Environment = keyof typeof ENVIRONMENTS;

export interface CommandResult {
  code: number;
  stdout: string;
  stderr: string;
}

export type Runner = (command: string, args: string[]) => Promise<CommandResult>;

/** Runs a command without a shell, so no argument is ever interpreted by one. */
export const runCommand: Runner = (command, args) =>
  new Promise((resolve, reject) => {
    const child = spawn(command, args, { stdio: ['ignore', 'pipe', 'pipe'] });
    let stdout = '';
    let stderr = '';
    child.stdout.on('data', (chunk: Buffer) => (stdout += chunk.toString()));
    child.stderr.on('data', (chunk: Buffer) => (stderr += chunk.toString()));
    child.on('error', reject);
    child.on('close', (code) => resolve({ code: code ?? 1, stdout, stderr }));
  });

export interface Container {
  name: string;
  service: string;
  state: string;
  status: string;
}

const PS_FORMAT = '{{.Names}}\t{{.Label "com.docker.compose.service"}}\t{{.State}}\t{{.Status}}';

export function parseContainers(output: string): Container[] {
  return output
    .split(/\r?\n/)
    .filter((line) => line.trim() !== '')
    .map((line) => {
      const [name = '', service = '', state = '', status = ''] = line.split('\t');
      return { name, service, state, status };
    })
    .sort((a, b) => a.service.localeCompare(b.service));
}

export async function listContainers(environment: Environment, run: Runner = runCommand): Promise<Container[]> {
  const project = ENVIRONMENTS[environment];
  const result = await run('docker', ['ps', '-a', '--filter', `label=com.docker.compose.project=${project}`, '--format', PS_FORMAT]);
  if (result.code !== 0) {
    throw new Error(`docker ps failed (is Docker running?): ${result.stderr.trim()}`);
  }
  return parseContainers(result.stdout);
}

/** The container of a service in the environment; throws with the services that exist when it is not there. */
export async function containerFor(environment: Environment, service: string, run: Runner = runCommand): Promise<Container> {
  const containers = await listContainers(environment, run);
  if (containers.length === 0) {
    throw new Error(`No containers in the '${environment}' environment (project ${ENVIRONMENTS[environment]}). Start it with \`gh optivem system start\` or \`./run-local.sh\`.`);
  }
  const container = containers.find((c) => c.service === service);
  if (!container) {
    throw new Error(`No service '${service}' in the '${environment}' environment. Services: ${containers.map((c) => c.service).join(', ')}.`);
  }
  return container;
}

const SINCE = /^(\d+[smhd]|\d{4}-\d{2}-\d{2}(T[\d:.]+Z?)?)$/;

/** The `docker logs` arguments for a container; `since` is a duration (10m, 2h) or an ISO date. */
export function logArgs(container: string, tail: number, since?: string): string[] {
  if (!Number.isInteger(tail) || tail < 1 || tail > 5000) throw new Error('tail must be a whole number from 1 to 5000.');
  if (since !== undefined && !SINCE.test(since)) throw new Error(`since must be a duration such as 10m or 2h, or an ISO date; got '${since}'.`);
  return ['logs', '--timestamps', '--tail', String(tail), ...(since ? ['--since', since] : []), container];
}

/** Lines (from stdout and stderr) that contain `contains`, ignoring case; all lines when it is empty. */
export function filterLines(output: string, contains?: string): string[] {
  const lines = output.split(/\r?\n/).filter((line) => line !== '');
  if (!contains) return lines;
  const needle = contains.toLowerCase();
  return lines.filter((line) => line.toLowerCase().includes(needle));
}
