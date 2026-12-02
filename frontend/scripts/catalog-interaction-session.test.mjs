import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import vm from 'node:vm'

const source = readFileSync(new URL('../src/utils/catalogInteractionSession.js', import.meta.url), 'utf8')
  .replace(/export function /g, 'function ')

function loadInteractionSession(sessionStorage) {
  const runtime = { sessionStorage }
  vm.runInNewContext(source, runtime)
  return runtime
}

test('an interaction survives a refresh in the same tab and is scoped to the current account', () => {
  const storage = new Map()
  const sessionStorage = {
    setItem: (key, value) => storage.set(key, value),
    getItem: key => storage.get(key),
  }
  const beforeInteraction = loadInteractionSession(sessionStorage)
  assert.equal(beforeInteraction.hasCatalogInteraction(), false)
  assert.equal(beforeInteraction.hasCatalogInteraction('account-a'), false)

  beforeInteraction.recordCatalogInteraction()
  beforeInteraction.recordCatalogInteraction('account-a')
  const afterRefresh = loadInteractionSession(sessionStorage)
  assert.equal(afterRefresh.hasCatalogInteraction(), false)
  assert.equal(afterRefresh.hasCatalogInteraction('account-a'), true)
  assert.equal(afterRefresh.hasCatalogInteraction('account-b'), false)
  assert.deepEqual([...storage], [['pc_catalog_interaction:account:account-a', '1']])
})

test('reads legacy searches for accounts and ignores old guest flags', () => {
  const storage = new Map([
    ['pc_catalog_search:guest', '1'],
    ['pc_catalog_interaction:guest', '1'],
    ['pc_catalog_search:account:account-a', '1'],
  ])
  const session = loadInteractionSession({ getItem: key => storage.get(key) })
  assert.equal(session.hasCatalogInteraction(), false)
  assert.equal(session.hasCatalogInteraction('account-a'), true)
  assert.equal(session.hasCatalogInteraction('account-b'), false)
})

test('an interaction still enables recommendations in memory when storage is unavailable', () => {
  const session = loadInteractionSession(undefined)
  assert.equal(session.hasCatalogInteraction('account-a'), false)
  session.recordCatalogInteraction('account-a')
  assert.equal(session.hasCatalogInteraction('account-a'), true)
})
