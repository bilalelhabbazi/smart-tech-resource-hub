package ma.isga.sth.connector;

import ma.isga.sth.domain.Enums.LicenseStatus;

import java.util.Locale;
import java.util.Set;

final class Licenses {
    private Licenses() {}

    private static final Set<String> PERMISSIVE = Set.of("MIT", "APACHE-2.0", "BSD-2-CLAUSE", "BSD-3-CLAUSE", "ISC",
            "UNLICENSE", "CC0-1.0", "0BSD", "ZLIB");
    private static final Set<String> ATTRIBUTION = Set.of("CC-BY-4.0", "CC-BY-SA-4.0", "MPL-2.0", "LGPL-3.0", "LGPL-2.1",
            "GPL-3.0", "GPL-2.0", "AGPL-3.0", "EPL-2.0");

    static LicenseStatus fromSpdx(String spdx) {
        if (spdx == null || spdx.isBlank() || "NOASSERTION".equalsIgnoreCase(spdx)) return LicenseStatus.TO_VERIFY;
        String s = spdx.toUpperCase(Locale.ROOT);
        if (PERMISSIVE.contains(s)) return LicenseStatus.ALLOWED;
        if (ATTRIBUTION.contains(s)) return LicenseStatus.ATTRIBUTION_REQUIRED;
        if (s.contains("NC")) return LicenseStatus.LIMITED_USE;
        return LicenseStatus.TO_VERIFY;
    }
}
