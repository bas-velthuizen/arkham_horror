import { describe, it, expect } from 'vitest'
import { mount } from '@vue/test-utils'
import { defineComponent, h } from 'vue'

/**
 * Placeholder that only proves the test stack (Vitest + jsdom + Vue Test Utils)
 * is wired. Delete once real component tests exist.
 */
describe('test harness', () => {
  it('mounts a component', () => {
    const Hello = defineComponent({ render: () => h('p', 'ok') })
    expect(mount(Hello).text()).toBe('ok')
  })
})
