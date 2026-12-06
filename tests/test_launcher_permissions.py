"""Twilight's source manifest declares exactly the permissions listed here; a new one is added here on purpose.

This was test_launcher_no_network, which held the Java launcher to no INTERNET permission and no
network code. Twilight needs the network (the weather and the album covers of what is playing), so that
promise is gone; what stays is its second half: every permission is a grant an owner's TV is asked
for, so the list in launcher/app/src/main/AndroidManifest.xml is pinned here exactly, each name beside
the reason the manifest gives for it. A permission added to that source manifest fails this test until
it is listed below with its reason; one dropped there fails it too, so the list cannot go stale.

What this does not check: the merged manifest the build produces. A permission a library's own manifest
brings in at merge time is not in the source file, so it does not reach this test.

Run from the repository root: python3 -m unittest discover -s tests -v
"""
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "launcher" / "app" / "src" / "main" / "AndroidManifest.xml"

ANDROID = "{http://schemas.android.com/apk/res/android}name"
# Both tags declare a permission: `uses-permission-sdk-23` is the same grant asked for on API 23 and
# later, which is how a TV-only manifest asks for a modern permission without the older one.
PERMISSION_TAGS = ("uses-permission", "uses-permission-sdk-23")

# What Twilight ships today, {name: tag}, each with the reason its manifest comment gives.
SHIPPED = {
    # The weather service and the album cover of what is playing.
    "android.permission.INTERNET": "uses-permission",
    # Whether the TV is on Ethernet, Wi-Fi or offline.
    "android.permission.ACCESS_NETWORK_STATE": "uses-permission",
    # The connected Wi-Fi network's name on the home screen.
    "android.permission.ACCESS_WIFI_STATE": "uses-permission",
    # The ambient screen's optional pictures (Android 13+), granted from the TV's settings.
    "android.permission.READ_MEDIA_IMAGES": "uses-permission",
    # The same pictures before Android 13 (maxSdkVersion 32).
    "android.permission.READ_EXTERNAL_STORAGE": "uses-permission",
    # The tile menu's "Close" ends an app's background processes.
    "android.permission.KILL_BACKGROUND_PROCESSES": "uses-permission",
    # Only granted to a privileged system install: "Close" shuts an app completely.
    "android.permission.FORCE_STOP_PACKAGES": "uses-permission",
    # Twilight's settings change the TV's idle time before the ambient screen.
    "android.permission.WRITE_SETTINGS": "uses-permission",
}


def permissions_in(text):
    """The permissions a manifest's own text declares (no merge), as `{name: tag}`, or raises ValueError on bad XML."""
    root = ET.fromstring(text)
    found = {}
    for element in root.iter():
        if element.tag in PERMISSION_TAGS:
            name = element.get(ANDROID)
            if name:
                found[name] = element.tag
    return found


def unreviewed_permissions(names):
    """The declared permissions not listed in SHIPPED, or [] - each one is an owner-visible grant."""
    return sorted(set(names) - set(SHIPPED))


class TreeTest(unittest.TestCase):
    def test_the_source_manifest_declares_exactly_the_permissions_listed_here(self):
        names = permissions_in(MANIFEST.read_text(encoding="utf-8"))
        added = unreviewed_permissions(names)
        self.assertEqual([], added,
                         "AndroidManifest.xml asks for %s, which Twilight did not ship before: every "
                         "permission is shown on the owner's TV, so one is added to SHIPPED here together "
                         "with its reason" % ", ".join(added))
        self.assertEqual(SHIPPED, names)

    def test_the_old_storage_grant_stops_at_android_12(self):
        root = ET.fromstring(MANIFEST.read_text(encoding="utf-8"))
        storage = [e for e in root.iter("uses-permission")
                   if e.get(ANDROID) == "android.permission.READ_EXTERNAL_STORAGE"]
        self.assertEqual(1, len(storage))
        self.assertEqual("32", storage[0].get("{http://schemas.android.com/apk/res/android}maxSdkVersion"))


class TheManifestReader(unittest.TestCase):
    """permissions_in() and its filter over manifests written here, so the rule keeps its teeth."""

    HEAD = ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n')
    TAIL = "</manifest>\n"

    def manifest(self, *lines):
        return self.HEAD + "".join("    %s\n" % line for line in lines) + self.TAIL

    def test_a_permission_is_read_with_its_tag(self):
        text = self.manifest('<uses-permission android:name="android.permission.INTERNET" />')
        self.assertEqual({"android.permission.INTERNET": "uses-permission"}, permissions_in(text))

    def test_the_sdk_23_tag_is_read_too(self):
        text = self.manifest('<uses-permission-sdk-23 android:name="android.permission.INTERNET" />')
        self.assertEqual({"android.permission.INTERNET": "uses-permission-sdk-23"}, permissions_in(text))

    def test_a_grant_twilight_does_not_ship_is_reported(self):
        text = self.manifest('<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />',
                             '<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />')
        self.assertEqual(["android.permission.BLUETOOTH_CONNECT"],
                         unreviewed_permissions(permissions_in(text)))

    def test_a_shipped_name_under_the_other_tag_is_not_the_shipped_list(self):
        names = dict(SHIPPED, **{"android.permission.INTERNET": "uses-permission-sdk-23"})
        self.assertNotEqual(SHIPPED, names)


if __name__ == "__main__":
    unittest.main()
