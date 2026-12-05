"""Cohérence des profils démo (sans base de données)."""
import re
from pathlib import Path

from app.scripts import demo_users as du

V4 = Path(__file__).resolve().parents[2] / "backend/src/main/resources/db/migration/V4__catalogue_taxonomy.sql"


def _career_slugs() -> set[str]:
    sql = V4.read_text(encoding="utf-8")
    return set(re.findall(r"INSERT INTO careers \(name[^)]*\) VALUES \('(?:[^']|'')*', '([^']*)'", sql))


def test_personas_use_existing_careers_and_distinct_jobs():
    slugs = _career_slugs()
    assert len(slugs) == 40
    careers = [p["career"] for p in du.PERSONAS]
    assert len(careers) == len(set(careers)), "un métier différent par profil"
    for p in du.PERSONAS:
        assert p["career"] in slugs and p["bridge"] in slugs
        assert p["bridge"] != p["career"]
        assert p["level"] in du.LEVEL_ORDER


def test_lead_accounts_are_unique_and_flagged_as_demo():
    emails = [f"{du.slug(f)}.{du.slug(l)}@{du.DOMAIN}" for f, l in (p["lead"] for p in du.PERSONAS)]
    assert len(emails) == len(set(emails))
    assert all(e.endswith("@demo.sth.local") for e in emails)
    assert du.slug("El Fassi") == "el-fassi"


def test_password_hash_is_bcrypt_for_spring():
    assert du.PASSWORD_HASH.startswith("$2a$12$") and len(du.PASSWORD_HASH) == 60
