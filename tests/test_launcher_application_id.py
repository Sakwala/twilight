"""The launcher installer takes the applicationId as an opt-in, and builds the default when it is not given one.

Some firmware only hands HOME to a launcher installed under a name on its allowlist: Xiaomi China sets on
Android 14 (HyperOS TV 3) want com.ts.launcher, and the same APK under the default falls through to
com.xiaomi.mitv.settings/.entry.FallbackHome with a black picture
(docs/devices/xiaomi-mitv-mftr0-hyperos3.md). The installers used to have no way to say so at all, so that
handover had to be done by hand.

Deliberately opt-in, with no auto-detection: nothing tells a China set from a global one before the launcher
is installed - the allowlist is a property of the installed launcher, not something the TV reports - so a
guess would rebuild every Xiaomi Android 14 set under a name it does not need. These tests hold that line:
the override reaches every step that addresses the TV, and with no override the default build is unchanged.

Twilight: the Windows twin (build-and-install.ps1) was removed, the build file is app/build.gradle.kts, and
until that file reads -PlauncherApplicationId the script refuses the override instead of building the
default under another name.

Run from the repository root: python3 -m unittest discover -s tests -v
"""
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
SH = ROOT / "launcher" / "build-and-install.sh"


def code(path):
    """The script without its comment lines, so a name in a comment does not count as a use."""
    return "\n".join(line for line in path.read_text(encoding="utf-8").splitlines()
                     if not line.lstrip().startswith("#"))


SH_CODE = code(SH)


class OptInTest(unittest.TestCase):
    def test_the_shell_takes_the_override(self):
        self.assertIn("LAUNCHER_APPLICATION_ID", SH_CODE)

    def test_the_override_reaches_gradle(self):
        """Without -PlauncherApplicationId the APK is built under the default and the choice is decoration."""
        self.assertIn("-PlauncherApplicationId", SH_CODE)

    def test_the_override_is_refused_while_the_build_file_ignores_it(self):
        """Twilight's build file does not read -PlauncherApplicationId yet; the script must say so, not build the default."""
        self.assertIn("grep -q launcherApplicationId app/build.gradle.kts", SH_CODE)
        self.assertIn("ERROR: LAUNCHER_APPLICATION_ID is set, but Twilight does not have that helper yet", SH_CODE)

    def test_the_default_build_is_unchanged(self):
        """No override: the Gradle line has to be what it was before this switch existed."""
        for body, task in ((SH_CODE, "assembleRelease"),):
            plain = [line for line in body.splitlines()
                     if task in line and "PlauncherApplicationId" not in line]
            self.assertTrue(plain, "the plain build line is still there")
            # Twilight's script collects the arguments in an array (TV_CONFIG adds -PtvConfig), and the plain
            # build is that array with nothing added.
            self.assertTrue(any(line.strip() == "GRADLE_ARGS=(assembleRelease -q --console=plain)"
                                for line in plain), plain)
            self.assertIn('./gradlew "${GRADLE_ARGS[@]}"', body)

    def test_the_default_is_read_from_gradle_not_copied(self):
        """One source of truth: the default comes from app/build.gradle.kts, not a second literal."""
        for body in (SH_CODE,):
            self.assertRegex(body, r"app/build\.gradle\.kts")
            self.assertRegex(body, r"launcherApplicationId")
        # The only place the literal may appear is the fallback for a file that cannot be read.
        self.assertLessEqual(SH_CODE.count("dev.sakwala.twilight"), 1, "no copies of the default in the shell")

    def test_no_detection_of_any_kind(self):
        """The maintainer's point: a guess would rebuild working sets. Nothing may infer the identity."""
        for body in (SH_CODE,):
            for probe in ("ro.boot.is_xiaomi", "ro.product.manufacturer", "ro.miui", "is_xiaomi"):
                self.assertNotIn(probe, body, f"{probe} would auto-detect")
            # No "if this looks like a Xiaomi set then use com.ts.launcher".
            self.assertNotRegex(body, r"if[^\n]*xiaomi[^\n]*com\.ts\.launcher", 
                                "the identity must not be inferred from the brand")

    def test_every_step_that_addresses_the_tv_uses_the_variable(self):
        """Build, start, force-stop, the grants and the Home check must agree on one identity.

        A leftover literal id in any of them addressed a package the TV may not have, which is the
        failure this switch exists to avoid. Twilight's script reads the default from the build file and has
        no fallback literal, so neither the old Java id nor Twilight's may appear in its code.
        """
        for name, body in (("shell", SH_CODE),):
            with self.subTest(script=name):
                self.assertNotIn("com.gathin.tvhome", body)
                self.assertNotIn("dev.sakwala.twilight", body)

    def test_the_activity_class_is_not_taken_from_the_application_id(self):
        """$APP_ID/.MainActivity expands to com.ts.launcher.MainActivity, a class that does not exist.

        The class name comes from the Kotlin namespace in app/build.gradle.kts and the HOME activity in the
        manifest, which does not follow an
        allowlisted applicationId: `am start -n com.ts.launcher/.MainActivity` answers
            Error type 3, Activity class {com.ts.launcher/com.ts.launcher.MainActivity} does not exist.
        So the class has to be spelled out unless the two names are the same, and the same applies to the
        accessibility services the installer enables.
        """
        for name, body in (("shell", SH_CODE),):
            with self.subTest(script=name):
                # No bare ".MainActivity" or ".$Name" left hanging off the id.
                self.assertNotRegex(body, r"\$APP_ID/\.MainActivity|\$appId/\.MainActivity",
                                    "the activity is spelled from the id alone")
                self.assertNotRegex(body, r"\$APP_ID/\.\$1|\$appId/\.\$Name",
                                    "the service is spelled from the id alone")
                # The namespace is read from the build file, and a prefix is chosen from it.
                self.assertIn("namespace", body)
                self.assertIn('case "$HOME_CLASS" in .*) HOME_CLASS="$APP_CLASS_PKG$HOME_CLASS" ;; esac', body)
                self.assertIn('HOME_COMPONENT="$APP_ID/$HOME_CLASS"', body)

    def test_the_namespace_is_read_from_gradle(self):
        """The script takes the class package from build.gradle.kts, so a rename there cannot desync it."""
        gradle = (ROOT / "launcher" / "app" / "build.gradle.kts").read_text(encoding="utf-8")
        self.assertTrue(re.search(r'^\s*namespace\s*=\s*"([^"]+)"', gradle, re.M),
                        "app/build.gradle.kts still declares a namespace")
        for name, body in (("shell", SH_CODE),):
            with self.subTest(script=name):
                self.assertRegex(body, r"app/build\.gradle\.kts")
                self.assertIn("namespace", body)

    def test_the_chooser_check_matches_the_resolved_id(self):
        """The chooser-tie path keeps the handover only when *our* launcher is a HOME claimant.

        It used to test the literal default id, so under an allowlisted id it never matched and a
        good handover was rolled back as if it had failed.
        """
        self.assertIn('grep -qx "$APP_ID"', SH_CODE)


if __name__ == "__main__":
    unittest.main()
