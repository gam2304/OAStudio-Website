import assert from 'node:assert/strict'
import { beforeEach, test } from 'node:test'
import type { Project } from '../types'
import { defaultHomeContent } from '../content/homeContent.ts'
import { readFeatured, readHomeContent, readProjectPage, saveFeatured, saveHomeContent, saveProjectPage } from './publicCache.ts'

const store = new Map<string, string>()
const storage = {
  getItem: (k: string) => store.get(k) ?? null,
  setItem: (k: string, v: string) => void store.set(k, v),
}
const install = (value: unknown) => Object.defineProperty(globalThis, 'localStorage', { value, configurable: true })
const project = (id: number) => ({ id }) as Project

beforeEach(() => {
  store.clear()
  install(storage)
})

test('keeps each visited page separately', () => {
  saveProjectPage(1, { items: [project(1)], pageCount: 3 })
  assert.equal(readProjectPage(2), null)
  saveProjectPage(2, { items: [project(2)], pageCount: 3 })
  assert.equal(readProjectPage(1)?.items[0].id, 1)
  assert.equal(readProjectPage(2)?.items[0].id, 2)
})

test('ignores corrupted entries', () => {
  saveProjectPage(1, { items: [], pageCount: 1 })
  saveFeatured([])
  saveHomeContent({})
  for (const bad of ['{oops', '{"sections":5}', 'null']) {
    for (const k of store.keys()) store.set(k, bad)
    assert.equal(readProjectPage(1), null)
    assert.equal(readFeatured(), null)
    assert.equal(readHomeContent(), null)
  }
})

test('works without storage', () => {
  install(undefined)
  saveProjectPage(1, { items: [], pageCount: 1 })
  assert.equal(readProjectPage(1), null)
})

test('fills gaps in cached home content with defaults', () => {
  assert.equal(readHomeContent(), null)
  saveHomeContent({ cta: { ...defaultHomeContent.cta, title: { fr: 'Bonjour', en: 'Hello' } } })
  assert.equal(readHomeContent()?.cta.title.en, 'Hello')
  assert.deepEqual(readHomeContent()?.hero, defaultHomeContent.hero)
})
