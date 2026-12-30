// Runs the app's tests against the emulators that `npm run test:app` has just started.
import { spawnSync } from 'node:child_process';

const gradle = process.platform === 'win32' ? '.\\gradlew.bat' : './gradlew';
const { status } = spawnSync(
  `${gradle} :app:testDebugUnitTest -PfirebaseEmulatorHost=127.0.0.1`,
  { cwd: new URL('../..', import.meta.url), shell: true, stdio: 'inherit' },
);
process.exit(status ?? 1);
