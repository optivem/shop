import { bindChannels } from '@optivem/optivem-testing';
import { bindTestEach } from '../../../../src/testkit/fixtures/bindTestEach.js';
import { withAppAt } from '../../../../src/testkit/fixtures/withApp.js';

const _test = withAppAt('acceptance');
const test = Object.assign(_test, { each: bindTestEach(_test) });
const { forChannels } = bindChannels(test);
export { test, forChannels };
export { expect } from '@playwright/test';
export { ChannelType } from '../../../../src/testkit/channel/channel-type.js';
