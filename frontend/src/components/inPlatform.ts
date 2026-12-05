import type { LicenseStatus } from '../api/types'

export const READABLE_LICENSES: LicenseStatus[] = ['ALLOWED', 'ATTRIBUTION_REQUIRED', 'LIMITED_USE']

export function youtubeId(url: string | null | undefined): string | null {
  if (!url) return null
  const m = url.match(/^https?:\/\/(?:www\.|m\.)?(?:youtube\.com\/(?:watch\?(?:.*&)?v=|embed\/(?!videoseries)|shorts\/|live\/)|youtube-nocookie\.com\/embed\/|youtu\.be\/)([A-Za-z0-9_-]{11})/)
  return m ? m[1] : null
}

export function youtubePlaylist(url: string | null | undefined): string | null {
  if (!url) return null
  const m = url.match(/^https?:\/\/(?:www\.)?youtube(?:-nocookie)?\.com\/(?:embed\/videoseries|playlist)\?(?:.*&)?list=([A-Za-z0-9_-]+)/)
  return m ? m[1] : null
}

export function githubRepo(url: string | null | undefined): [string, string] | null {
  if (!url) return null
  const m = url.match(/^https:\/\/(?:www\.)?github\.com\/([A-Za-z0-9_.-]+)\/([A-Za-z0-9_.-]+?)(?:\.git)?(?:\/.*)?$/)
  return m ? [m[1], m[2]] : null
}

/** Mode d'affichage dans la plateforme. */
export type Viewer = 'video' | 'playlist' | 'repo' | 'reader' | 'link'

export function viewerFor(r: { canonicalUrl: string; embedUrl?: string | null; licenseStatus: LicenseStatus; thumbnailUrl?: string | null }): Viewer {
  if (youtubeId(r.embedUrl) || youtubeId(r.canonicalUrl)) return 'video'
  if (youtubePlaylist(r.embedUrl)) return 'playlist'
  if (githubRepo(r.canonicalUrl)) return 'repo'
  if (READABLE_LICENSES.includes(r.licenseStatus)) return 'reader'
  return 'link'
}
