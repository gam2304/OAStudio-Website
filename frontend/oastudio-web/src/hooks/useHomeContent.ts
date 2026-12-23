import { useEffect, useState } from 'react'
import { withDefaults, type HomeContent } from '../content/homeContent'
import { getHomeContent } from '../services/publicApi'
import { readHomeContent, saveHomeContent } from '../services/publicCache'

// Last loaded content, so returning to a page doesn't flash the defaults before the admin's version
let cached: HomeContent | null = readHomeContent()

/** Admin-edited landing page content merged with defaults; null only while a first-time visitor's content loads. */
export function useHomeContent() {
  const [content, setContent] = useState(cached)
  useEffect(() => {
    let active = true
    getHomeContent().then(
      (saved) => {
        cached = withDefaults(saved)
        saveHomeContent(saved)
      },
      () => {
        cached ??= withDefaults(null) // API down: show the built-in content
      },
    ).then(() => active && setContent(cached))
    return () => {
      active = false
    }
  }, [])
  return content
}

/** Lets the admin editor show its saved version immediately on the public site after saving. */
export const setCachedHomeContent = (content: HomeContent) => {
  cached = content
  saveHomeContent(content)
}
