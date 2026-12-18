import { test } from 'node:test'
import assert from 'node:assert/strict'
import { check } from './check.mjs'

const note = 'type: fixed\ndescription: Таймер работает в фоне.\nissue: 142'
const added = [['A', 'changelog/timer.yaml']]
const internal = { labels: [{ name: 'no-changelog' }], body: 'No changelog: CI only' }

test('validate every note even with an exemption', () => {
  check(added, { labels: [] }, () => note)
  for (const bad of [note + '\nissue: 0', note.replace('142', '-1'),
    note.replace('fixed', 'fix'), 'type: added\ndescription: English only',
    'type: added\ndescription: Раз. Два. Три.']) {
    assert.throws(() => check([...added, ['A', 'changelog/b.yaml']], internal,
      path => path.endsWith('b.yaml') ? bad : note), /b.yaml/)
  }
})

test('editing old notes does not replace a new note or a justified exemption', () => {
  check([], internal)
  for (const pr of [{ ...internal, labels: [] }, { ...internal, body: 'No changelog:  \n' }])
    assert.throws(() => check([['M', 'changelog/old.yaml']], pr, () => note), /no-changelog/)
})

test('dependabot PRs with no-changelog label pass without a body reason', () => {
  check([], { labels: [{ name: 'no-changelog' }], user: { login: 'dependabot[bot]' }, body: 'Bumps gradle' })
  assert.throws(() => check([], { labels: [], user: { login: 'dependabot[bot]' }, body: 'Bumps gradle' }), /no-changelog/)
})
