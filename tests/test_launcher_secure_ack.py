"""Twilight's installer sends no WRITE_SECURE_SETTINGS grant or revoke, and no location grant.

The Java launcher's installers granted WRITE_SECURE_SETTINGS (to restore its accessibility key services)
or revoked it, and accepted the step only on a marker line the TV echoed back (`secure-settings-revoked`,
`restore-granted`). Twilight has no such helpers, so build-and-install.sh dropped the step, the marker check
(ACK_FOUND) and the location grant on purpose, and refuses RESTORE_KEY_SERVICES before anything reaches
the TV (tests/test_launcher_min_sdk.py runs that refusal). What is left to hold here is that none of those
commands creeps back into the script's code.

Run from the repository root: python3 -m unittest discover -s tests -v
"""
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[1]
SH = ROOT / "launcher" / "build-and-install.sh"


def code():
    """The script without its comment lines, so a name in a comment does not count as a use."""
    return "\n".join(line for line in SH.read_text(encoding="utf-8").splitlines()
                     if not line.lstrip().startswith("#"))


class NoSecureSettingsStepTest(unittest.TestCase):
    def test_the_installer_sends_no_grant_or_revoke(self):
        body = code()
        for needle in ("WRITE_SECURE_SETTINGS", "pm grant", "pm revoke", "ACCESS_FINE_LOCATION",
                       "ACCESS_COARSE_LOCATION", "secure-settings-revoked", "restore-granted", "ACK_FOUND",
                       "enabled_accessibility_services"):
            with self.subTest(needle=needle):
                self.assertNotIn(needle, body)

    def test_the_old_helpers_are_refused_not_ignored(self):
        body = code()
        self.assertIn("for v in HOME_KEY_SERVICE INPUT_KEY_SERVICE RESTORE_KEY_SERVICES; do", body)
        self.assertIn("but Twilight does not have that helper yet; nothing was sent to the TV.", body)


if __name__ == "__main__":
    unittest.main()
