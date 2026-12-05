# Catalogue complet des technologies informatiques

Source : `Catalogue_complet_technologies_informatiques.xlsx` (17 domaines, 79 sous-domaines, 7 fondamentaux,
40 métiers, 4 niveaux, 13 familles de certifications).

## Génération

```bash
pip install openpyxl
python3 scripts/catalog/build_catalog.py
```

Le script produit :

| Fichier | Contenu |
|---|---|
| `backend/src/main/resources/db/migration/V4__catalogue_taxonomy.sql` | tables `domains`, `careers`, colonnes ajoutées à `categories` (domaine, langages, frameworks, outils, métiers, niveau) |
| `backend/src/main/resources/seed/catalog_v2.json` | ≈ 680 ressources : documentation officielle, cours, dépôts GitHub, vidéos YouTube, certifications |
| `backend/src/main/resources/seed/guide.json` | niveaux (attentes, livrables, progression) et notes de lecture |

Sources des ressources :

- `scripts/catalog/docs.py` : documentation et cours officiels par sous-domaine + pages officielles des certifications.
- `scripts/catalog/repos.py` : dépôts GitHub (existence vérifiée par `git ls-remote`, licence lue dans le fichier LICENSE ;
  résultat brut dans `repo_licenses_detected.txt`).
- `scripts/catalog/videos.py` : vidéos YouTube (titre et chaîne vérifiés via l'oEmbed officiel).

## Statut de licence

| Licence | Statut |
|---|---|
| MIT, Apache-2.0, BSD, ISC, CC0, PostgreSQL | `ALLOWED` (lecture intégrée) |
| GPL, AGPL, LGPL, MPL, EPL, CC BY, CC BY-SA, OSL | `ATTRIBUTION_REQUIRED` (lecture intégrée + attribution) |
| CC BY-NC*, BUSL, SSPL, Elastic | `LIMITED_USE` |
| Contenu propriétaire / site éditeur | `LINK_ONLY` (jamais reproduit, ouverture du site source) |
| Licence non déterminée | `TO_VERIFY` (à confirmer par l'administrateur) |

Les vidéos sont lues via le lecteur YouTube officiel intégré (aucun téléchargement).
Les pages évoluent : le contrôle des liens (Administration → Tâches → Vérifier 50 liens, à relancer) signale les URL devenues indisponibles.
