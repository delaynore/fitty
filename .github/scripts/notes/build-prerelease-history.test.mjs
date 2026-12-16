import assert from 'node:assert/strict'
import { test } from 'node:test'
import { buildPrereleaseHistory } from './build-prerelease-history.mjs'

const stableRef = 'refs/tags/v2-build-9'
const branchA = 'a'.repeat(40)
const branchB = 'b'.repeat(40)
const branchA2 = 'c'.repeat(40)
const timestamp = '2026-12-15T00:00:00Z'
const release = (tag_name, apk, { prerelease = true, history = false, draft = false } = {}) => ({
  tag_name, prerelease, draft, published_at: timestamp,
  assets: [{ name: apk }, ...(history ? [{ name: 'prerelease-history.json' }] : [])],
})

const stable = release('v2-build-9', 'fitty-9.apk', { prerelease: false })
const legacy = release('pre-build-144', 'fitty-prerelease-144.apk')
const alpha = release('pre-build-145', 'fitty-prerelease-145.apk', { history: true })
const beta = release('pre-build-146', 'fitty-prerelease-146.apk', { history: true })
const note = description => ({ type: 'added', description })
const stableNotes = { stable: note('Изменение стабильной версии.') }
const alphaNotes = { ...stableNotes, alpha: note('Функция первой ветки.') }
const betaNotes = { ...stableNotes, beta: note('Функция второй ветки.') }
const trees = new Map([[stableRef, stableNotes], [branchA, alphaNotes], [branchB, betaNotes]])

function build({ commit, versionCode, branch, ancestors, tree, releases, prior }) {
  const paths = keys => keys.map(key => `changelog/${key}.yaml\0`).join('')
  return buildPrereleaseHistory({
    versionCode, versionName: `pre.${versionCode}`, branch, releases,
    loadHistory: tag => {
      assert.equal(tag, `pre-build-${prior[0].versionCode}`)
      return prior
    },
    git: (command, ...args) => {
      switch (command) {
        case 'merge-base':
          if (!ancestors.includes(args[1])) throw Object.assign(Error('Not an ancestor'), { status: 1 })
          return ''
        case 'tag': return ancestors.filter(ref => ref.startsWith('refs/tags/')).map(ref => ref.slice(10)).join('\n')
        case 'rev-parse': return commit
        case 'diff': return paths(Object.keys(tree).filter(key => !(key in trees.get(args[4]))))
        case 'ls-tree': return paths(Object.keys(tree))
        case 'show': return JSON.stringify(tree[args[0].slice('HEAD:changelog/'.length, -'.yaml'.length)])
        default: throw Error(`Unexpected Git command: ${command}`)
      }
    },
  })
}

test('switch between independent Fitty Test branches and return without mixing their notes', () => {
  const first = build({ commit: branchA, versionCode: 145, branch: 'feature/alpha',
    ancestors: [stableRef], tree: alphaNotes, releases: [legacy, stable] })
  assert.deepEqual(first.history[0].notes, [alphaNotes.alpha])
  assert.equal(first.history[0].publishedAt, null)

  const second = build({ commit: branchB, versionCode: 146, branch: 'feature/beta',
    ancestors: [stableRef], tree: betaNotes, releases: [legacy, alpha, stable], prior: first.history })
  assert.deepEqual(second.history.map(({ versionCode, branch, notes }) => [versionCode, branch, notes]), [
    [146, 'feature/beta', [betaNotes.beta]], [145, 'feature/alpha', [alphaNotes.alpha]],
  ])
  assert.equal(second.history[1].publishedAt, timestamp)
  assert.match(second.markdown, /feature\/beta.*сборка 146/u)
  assert.match(second.markdown, /Функция второй ветки/u)
  assert.doesNotMatch(second.markdown, /первой ветки|стабильной версии/u)

  const draft = release('pre-build-147-draft', 'fitty-prerelease-147.apk', { history: true, draft: true })
  const third = build({ commit: branchA2, versionCode: 147, branch: 'feature/alpha',
    ancestors: [stableRef, branchA], tree: alphaNotes,
    releases: [alpha, stable, draft, beta], prior: second.history })
  assert.deepEqual(third.history.map(({ versionCode }) => versionCode), [147, 146, 145])
  assert.deepEqual(third.history[0].notes, [])
  assert.match(third.markdown, /Изменений для пользователей нет/u)
})

test('start history for a branch outside the published stable lineage', () => {
  const first = build({ commit: branchA, versionCode: 145, branch: 'older-branch',
    ancestors: [], tree: { alpha: alphaNotes.alpha }, releases: [stable, legacy] })
  assert.deepEqual(first.history[0].notes, [alphaNotes.alpha])
})
