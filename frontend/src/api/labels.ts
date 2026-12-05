import type { Level, LicenseStatus, ResourceStatus, ResourceType } from './types'

export const TYPE_LABELS: Record<ResourceType, string> = {
  COURSE: 'Cours', VIDEO: 'Vidéo', DOCUMENTATION: 'Documentation', REPOSITORY: 'Dépôt', ARTICLE: 'Article',
  TOOL: 'Outil', BOOK: 'Livre', DATASET: 'Dataset', CERTIFICATION: 'Certification',
}
export const LEVEL_LABELS: Record<Level, string> = { BEGINNER: 'Débutant', INTERMEDIATE: 'Intermédiaire', ADVANCED: 'Avancé' }
export const STATUS_LABELS: Record<ResourceStatus, string> = {
  ACTIVE: 'Active', PENDING_REVIEW: 'En revue', TO_VERIFY: 'À vérifier', UNAVAILABLE: 'Indisponible', RETIRED: 'Retirée',
}
export const LICENSE_LABELS: Record<LicenseStatus, string> = {
  ALLOWED: 'Réutilisation autorisée', ATTRIBUTION_REQUIRED: 'Attribution requise', LIMITED_USE: 'Usage limité',
  LINK_ONLY: 'Lien uniquement', UNKNOWN: 'Inconnue', TO_VERIFY: 'À vérifier',
}
export const LANG_LABELS: Record<string, string> = { fr: 'Français', en: 'Anglais', ar: 'Arabe', es: 'Espagnol' }

export function duration(min: number | null | undefined): string | null {
  if (!min) return null
  if (min < 60) return `${min} min`
  const h = Math.round(min / 6) / 10
  return `${h} h`
}
