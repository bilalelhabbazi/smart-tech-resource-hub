package ma.isga.sth.domain;

/** Énumérations métier partagées. */
public final class Enums {
    private Enums() {}

    public enum ResourceType { COURSE, VIDEO, DOCUMENTATION, REPOSITORY, ARTICLE, TOOL, BOOK, DATASET, CERTIFICATION }

    public enum Level { BEGINNER, INTERMEDIATE, ADVANCED }

    /** Cycle de vie d'une ressource : seules les ressources ACTIVE sont visibles publiquement. */
    public enum ResourceStatus { ACTIVE, PENDING_REVIEW, TO_VERIFY, UNAVAILABLE, RETIRED }

    /** Statuts de licence (gouvernance des données, §12). */
    public enum LicenseStatus { ALLOWED, ATTRIBUTION_REQUIRED, LIMITED_USE, LINK_ONLY, UNKNOWN, TO_VERIFY }

    public enum EventType {
        IMPRESSION, VIEW, CLICK, RECO_CLICK, OUTBOUND_CLICK, SEARCH, FAVORITE, UNFAVORITE,
        RATING, PROGRESS_START, PROGRESS_UPDATE, PROGRESS_COMPLETE, SHARE,
        /** Lecteur vidéo intégré : lecture, pause, déplacement, temps regardé (heartbeat), fin, vitesse. */
        VIDEO_PLAY, VIDEO_PAUSE, VIDEO_SEEK, VIDEO_PROGRESS, VIDEO_COMPLETE, VIDEO_RATE,
        /** Lecteur intégré : lecture d'une page (value = % de défilement atteint, dwellMs = temps de lecture). */
        DOC_READ,
        /** Explorateur de dépôt : ouverture d'un fichier ou d'un dossier (metadata = chemin). */
        REPO_FILE_VIEW
    }

    public enum ProgressStatus { IN_PROGRESS, COMPLETED }

    public enum RecoMode { MANUAL, DEFAULT, AUTO }

    public enum RecoSlot { FOR_YOU, SIMILAR, POPULAR, TRENDING, BY_TECHNOLOGY, NEW, CONTINUE }

    public enum ModelStatus { CANDIDATE, VALIDATED, REJECTED, ARCHIVED }

    public enum JobKind { CSV, JSON, URL, API_SYNC, LINK_CHECK }

    public enum JobStatus { RUNNING, SUCCESS, PARTIAL, FAILED }
}
