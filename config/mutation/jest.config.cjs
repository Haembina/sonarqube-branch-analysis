const path = require('node:path');

const suite = require('../../jest.config.cjs');

const LONGEST_TEST_MS = 30_000;

module.exports = {
  ...suite,
  setupFilesAfterEnv: [...suite.setupFilesAfterEnv, path.join(__dirname, 'short-waits.setup.cjs')],
  testTimeout: LONGEST_TEST_MS,
};
