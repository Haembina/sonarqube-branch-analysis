const { configure } = require('@testing-library/react');

const LONGEST_WAIT_MS = 3000;

configure({ asyncUtilTimeout: LONGEST_WAIT_MS });
