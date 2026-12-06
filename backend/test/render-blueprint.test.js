const fs = require('node:fs');
const yaml = require('yaml');
const assert = require('node:assert/strict');

const blueprint = yaml.parse(fs.readFileSync(require('node:path').join(__dirname, '../../render.yaml'), 'utf8'));
assert.equal(blueprint.services.length, 1);
const web = blueprint.services.find((service) => service.type === 'web');
assert.ok(web, 'web service must exist');
assert.equal(web.rootDir, 'backend');
assert.equal(web.healthCheckPath, '/ping');
console.log('Render web service and /ping health-check wiring are valid');