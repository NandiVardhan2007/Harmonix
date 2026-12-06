const fs = require('node:fs');
const yaml = require('yaml');
const assert = require('node:assert/strict');

const blueprint = yaml.parse(fs.readFileSync(require('node:path').join(__dirname, '../../render.yaml'), 'utf8'));
assert.equal(blueprint.services.length, 2);
const web = blueprint.services.find((service) => service.type === 'web');
const cron = blueprint.services.find((service) => service.type === 'cron');
assert.ok(web, 'web service must exist');
assert.ok(cron, 'cron service must exist');
assert.equal(web.rootDir, 'backend');
assert.equal(cron.rootDir, 'backend');
assert.equal(cron.plan, 'starter');
assert.equal(web.healthCheckPath, '/ping');
assert.equal(cron.schedule, '*/10 * * * *');
assert.equal(cron.startCommand, 'npm run ping');
assert.deepEqual(cron.envVars.find((env) => env.key === 'PING_HOST').fromService, {
  type: 'web', name: web.name, property: 'host',
});
console.log('Render Blueprint structure and service wiring are valid');
