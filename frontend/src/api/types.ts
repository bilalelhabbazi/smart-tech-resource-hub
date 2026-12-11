export type ResourceType = 'COURSE' | 'VIDEO' | 'DOCUMENTATION' | 'REPOSITORY' | 'ARTICLE' | 'TOOL' | 'BOOK' | 'DATASET' | 'CERTIFICATION'
export type Level = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED'
export type ResourceStatus = 'ACTIVE' | 'PENDING_REVIEW' | 'TO_VERIFY' | 'UNAVAILABLE' | 'RETIRED'
export type LicenseStatus = 'ALLOWED' | 'ATTRIBUTION_REQUIRED' | 'LIMITED_USE' | 'LINK_ONLY' | 'UNKNOWN' | 'TO_VERIFY'
export type RecoSlot = 'FOR_YOU' | 'SIMILAR' | 'POPULAR' | 'TRENDING' | 'BY_TECHNOLOGY' | 'NEW' | 'CONTINUE'
export type RecoMode = 'MANUAL' | 'DEFAULT' | 'AUTO'
export type ModelStatus = 'CANDIDATE' | 'VALIDATED' | 'REJECTED' | 'ARCHIVED'

export interface User { id: number; email: string; displayName: string; role: 'USER' | 'ADMIN'; onboardingDone: boolean }
export interface AuthResponse { token: string; expiresIn: number; user: User }

export interface ResourceCard {
  id: number; title: string; description: string | null; canonicalUrl: string; thumbnailUrl: string | null
  resourceType: ResourceType; category: string | null; level: Level | null; language: string | null
  estimatedDuration: number | null; publisher: string | null; technologies: string[]; sourceName: string | null
  licenseStatus: LicenseStatus; status: ResourceStatus; embedUrl: string | null
}

export interface ResourceDetail extends ResourceCard {
  categoryId: number | null; author: string | null; publishedAt: string | null
  license: string | null; attribution: string | null; usageNotes: string | null; tags: string[]
  externalId: string | null; collectedAt: string; lastCheckedAt: string | null
  averageRating: number | null; ratingsCount: number; favoritesCount: number
}

export interface UserResourceState {
  favorite: boolean; myRating: number | null; myComment: string | null
  progressStatus: 'IN_PROGRESS' | 'COMPLETED' | null; progressPercent: number | null
}

export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

export interface Taxonomy {
  categories: { id: number; name: string; slug: string; description: string | null; resourceCount: number }[]
  technologies: { id: number; name: string; slug: string }[]
  types: ResourceType[]; levels: Level[]; languages: string[]; sources: string[]
}

export interface RecommendedItem { resource: ResourceCard; score: number; reason: string; position: number }
export interface RecommendationResponse {
  requestId: string; slot: RecoSlot; mode: RecoMode; model: string; modelVersion: string | null
  fallback: boolean; items: RecommendedItem[]
}

export interface Rating { id: number; userName: string; score: number; comment: string | null; updatedAt: string }
export interface Progress { resource: ResourceCard; status: 'IN_PROGRESS' | 'COMPLETED'; percent: number; updatedAt: string }
export interface Preferences {
  level: Level | null; technologies: string[]; languages: string[]; goals: string | null
  onboardingDone: boolean; trackingOptIn: boolean; career?: string | null
}
export interface HistoryItem { eventId: number; type: string; resource: ResourceCard | null; at: string }

export interface ResourceUpsert {
  title: string; description?: string | null; canonicalUrl: string; embedUrl?: string | null; thumbnailUrl?: string | null
  resourceType: ResourceType; category?: string | null; level?: Level | null; language?: string | null
  estimatedDuration?: number | null; author?: string | null; publisher?: string | null; publishedAt?: string | null
  license?: string | null; licenseStatus?: LicenseStatus | null; attribution?: string | null; usageNotes?: string | null
  technologies?: string[]; tags?: string[]; sourceName?: string | null; externalId?: string | null
  status?: ResourceStatus | null
}

export interface ImportReport {
  jobId: number; dryRun: boolean; found: number; created: number; updated: number; duplicates: number
  failed: number; errors: string[]
}

export interface RecoConfig {
  slot: RecoSlot; mode: RecoMode; modelName: string; modelVersion: string | null; defaultModel: string; topN: number
  weights: Record<string, number>; timeWindowDays: number; diversity: number; freshness: number; minScore: number
  excludeSeenDays: number; updatedBy: string | null; updatedAt: string
  effectiveModel: string; effectiveVersion: string | null; effectiveReason: string
}
export interface ConfigHistory { id: number; slot: string; changedBy: string; changedAt: string; oldConfig: string | null; newConfig: string; reason: string | null }

export interface Evaluation {
  k: number; precision: number | null; recall: number | null; ndcg: number | null; map: number | null; mrr: number | null
  coverage: number | null; diversity: number | null; novelty: number | null; nEvalUsers: number | null; splitAt: string | null
}
export interface ModelVersion {
  id: number; modelName: string; version: string; status: ModelStatus; isDefault: boolean; trainedAt: string
  params: string | null; metrics: string | null; mlflowRunId: string | null; nUsers: number | null; nItems: number | null
  nInteractions: number | null; passesGate: boolean; validatedBy: string | null; validatedAt: string | null
  notes: string | null; evaluations: Evaluation[]
}
export interface ModelCatalogEntry { name: string; label: string; family: string; needsTraining: boolean; slots: RecoSlot[]; dataSufficient: boolean }
export interface ModelCatalog {
  models: ModelCatalogEntry[]; interactions: number; users: number; collaborativeReady: boolean; ml: Record<string, unknown>
}

export interface KeyCount { key: string; count: number }
export interface Dashboard {
  users: number; newUsers7d: number; activeUsers7d: number; activeUsers30d: number; resources: number
  activeResources: number; searches7d: number; zeroResultSearches7d: number; eventsByType30d: KeyCount[]
  daily30d: { day: string; counts: Record<string, number> }[]; topSearches: KeyCount[]; topResources: KeyCount[]
  recoCtr: { slot: string; model: string; version: string; lists: number; items: number; clicks: number; ctr: number; avgLatencyMs: number | null; fallbacks: number }[]
  resourcesByType: KeyCount[]; resourcesByStatus: KeyCount[]; licenseStatus: KeyCount[]
  video: { watchMinutes30d: number; sessions30d: number; viewers30d: number; completionRate: number; avgWatchedRatio: number
    pauses30d: number; seeks30d: number; topVideosMinutes: KeyCount[] }
  quality: { missingDescription: number; withoutTechnology: number; toVerifyLicense: number; unavailable: number; pendingReview: number }
  generatedAt: string
}
export interface Source {
  id: number; name: string; kind: string; connector: string | null; baseUrl: string | null; enabled: boolean
  syncQuery: string | null; syncIntervalH: number; dailyQuota: number; autoApprove: boolean; lastSyncAt: string | null; termsUrl: string | null
}
export interface Job {
  id: number; source: string | null; kind: string; status: string; dryRun: boolean; startedAt: string; finishedAt: string | null
  found: number; created: number; updated: number; duplicates: number; failed: number; log: string | null; triggeredBy: string | null
}
export interface AdminUser { id: number; email: string; displayName: string; role: string; enabled: boolean; createdAt: string; lastLoginAt: string | null }
export interface AuditEntry { id: number; actor: string; action: string; target: string | null; details: string | null; createdAt: string }

export interface ReaderPage {
  resourceId: number; url: string; title: string; html: string | null; siteName: string | null; license: string | null
  licenseStatus: LicenseStatus; attribution: string | null; readable: boolean; reason: string | null; wordCount: number; fetchedAt: string
}
export interface RepoView {
  owner: string; repo: string; fullName: string; description: string | null; stars: number; forks: number; openIssues: number
  license: string | null; defaultBranch: string; topics: string[]; language: string | null; avatarUrl: string | null
  pushedAt: string | null; readmeHtml: string | null; htmlUrl: string
}
export interface RepoEntry { name: string; path: string; type: string; size: number }
export interface RepoContent {
  path: string; type: 'dir' | 'file'; entries: RepoEntry[] | null; fileName: string | null; html: string | null; text: string | null
  language: string | null; size: number; tooLarge: boolean; binary: boolean; imageUrl: string | null; htmlUrl: string
}

// ---------------------------------------------------------------- catalogue Excel : domaines / métiers
export interface Subdomain {
  id: number; name: string; slug: string; description: string | null
  languages: string[]; frameworks: string[]; tools: string[]; careers: string[]
  levelHint: string | null; resourceCount: number; typeCounts: Record<string, number>
}
export interface Domain {
  id: number; name: string; slug: string; description: string | null; kind: 'DOMAIN' | 'FUNDAMENTALS'
  resourceCount: number; subdomains: Subdomain[]
}
export interface Career {
  id: number; name: string; slug: string; domain: string | null; domainSlug: string | null; area: string | null
  mission: string | null; skills: string | null; technologies: string[]
  subdomains: { name: string; slug: string }[]; levelHint: string | null
}
export interface Guide {
  levels: { level: string; expectations: string; deliverables: string; howToProgress: string }[]
  notes: { topic: string; note: string }[]
}

// ---------------------------------------------------------------- guides intégrés (un par rôle)
export interface GuideSection {
  id: string; title: string; summary?: string
  steps?: string[]; items?: { term: string; text: string }[]; tips?: string[]
  links?: { label: string; to: string }[]
}
export interface PlatformGuide {
  title: string; audience: 'USER' | 'ADMIN'; intro: string; sections: GuideSection[]
}
