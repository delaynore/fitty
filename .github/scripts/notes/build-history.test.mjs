import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

test('carry Test notes into stable once, including retries and an empty next release', t => {
  const cwd = mkdtempSync(join(tmpdir(), 'fitty-history-'))
  t.after(() => rmSync(cwd, { recursive: true, force: true }))
  const env = { ...process.env, VERSION_NAME: '2.1', VERSION_CODE: '10',
    PREVIOUS_TAG: 'v2.0.0-build-9', NOTES_FILE: 'notes.md' }
  delete env.PREVIOUS_HISTORY
  const git = (...args) => execFileSync('git', ['-c', 'commit.gpgsign=false', '-c', 'tag.gpgsign=false', ...args], { cwd, env })
  const build = () => {
    execFileSync(process.execPath, [fileURLToPath(new URL('./build-history.mjs', import.meta.url))], { cwd, env })
    return JSON.parse(readFileSync(join(cwd, 'app/build/generated/release-history/stable.json')))
  }
  for (const role of ['AUTHOR', 'COMMITTER']) {
    env[`GIT_${role}_NAME`] = 'Test'
    env[`GIT_${role}_EMAIL`] = 'test@example.org'
  }
  git('init', '-q')
  mkdirSync(join(cwd, 'release-history'))
  writeFileSync(join(cwd, 'release-history/stable.yaml'), '- {versionCode: 9, versionName: "2.0", notes: []}')
  git('add', '.')
  git('commit', '-qm', 'Stable')
  git('tag', env.PREVIOUS_TAG)
  mkdirSync(join(cwd, 'changelog'))
  writeFileSync(join(cwd, 'changelog/test.yaml'), 'type: added\ndescription: Добавлен таймер.')
  git('add', 'changelog')
  git('commit', '-qm', 'Test')
  git('tag', 'pre-build-145-123')
  git('commit', '--allow-empty', '-qm', 'Prepare stable')
  const first = build()
  assert.deepEqual(first[0].notes, [{ type: 'added', description: 'Добавлен таймер.' }])
  assert.deepEqual(build(), first)
  git('tag', 'v2.1-build-10')
  writeFileSync(join(cwd, 'previous.json'), JSON.stringify(first))
  Object.assign(env, { PREVIOUS_HISTORY: 'previous.json', PREVIOUS_CODE: '10',
    PREVIOUS_TAG: 'v2.1-build-10', PREVIOUS_PUBLISHED_AT: '2026-12-15T00:00:00Z', VERSION_CODE: '11' })
  const next = build()
  assert.deepEqual(next.map(r => [r.versionCode, r.notes.length]), [[11, 0], [10, 1], [9, 0]])
  assert.equal(next[1].publishedAt, env.PREVIOUS_PUBLISHED_AT)
  assert.match(readFileSync(join(cwd, 'notes.md'), 'utf8'), /Изменений для пользователей нет/)
})
