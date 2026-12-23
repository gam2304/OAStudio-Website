// Last seen public content, kept in the browser and shown while the API responds
import { withDefaults, type HomeContent } from '../content/homeContent.ts'
import type { Project } from '../types'

export interface CachedPage {
  items: Project[]
  pageCount: number
}

const PREFIX = 'oastudio:public:v1:'

function read<T>(key: string, parse: (value: unknown) => T | null): T | null {
  try {
    const value: unknown = JSON.parse(localStorage.getItem(PREFIX + key) ?? 'null')
    return value === null ? null : parse(value)
  } catch {
    return null // storage blocked or entry corrupted
  }
}

function save(key: string, value: unknown) {
  try {
    localStorage.setItem(PREFIX + key, JSON.stringify(value))
  } catch {
    // storage blocked or full: the site still works without the cache
  }
}

// One entry per unfiltered projects page the visitor has opened
export const readProjectPage = (page: number) =>
  read(`projects:${page}`, (v) => {
    const cached = v as CachedPage
    return Array.isArray(cached.items) && cached.pageCount >= page ? cached : null
  })
export const saveProjectPage = (page: number, cached: CachedPage) => save(`projects:${page}`, cached)

// Only the projects featured on the home page
export const readFeatured = () => read('featured', (v) => (Array.isArray(v) ? (v as Project[]) : null))
export const saveFeatured = (projects: Project[]) => save('featured', projects)

export const readHomeContent = () => read('home', (v) => withDefaults(v as Partial<HomeContent>))
export const saveHomeContent = (content: Partial<HomeContent>) => save('home', content)
