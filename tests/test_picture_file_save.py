"""tools/picture_file.py publishes a picture by rename, so a failed write cannot cut the old one short.

`tools/flamechart.py` and `tools/screendiff.py` hand their pictures to `picture_file.save()`. Pillow opens
the destination before it encodes (`ImageFile.save()` opens it `w+b`, then calls the encoder), so a full
disk, an encoder that raises, or a file the run may not rewrite would each leave whatever the encoder had
already written under the picture's own name.

The tests here hold `picture_file.save()` to the four things that make it safe to call on a file that is
already there - the old picture survives a failed encode, a symlink keeps its link, a second hard link or
a device is refused before anything is encoded, and an existing file's mode is carried onto the new one -
and to the two shapes a fresh file takes (the mode `open()` left, and a staging folder that cannot be
removed after the rename being a warning rather than a failed write). They need no Pillow: the
"encoder" is a stand-in whose `save()` writes what a real one writes before it fails.

Brought over from upstream's tests/test_card_picture_staging.py (2026-12-07). Its EncoderInTheScriptsTest
and RealRedrawTest read the README card scripts (readme_stats.py, readme_featured.py, readme_card.py),
which this fork removed, and are left out.

Five of the cases below read a mode bit or follow a symlink and skip themselves where those are absent:
Windows keeps no mode bits for a rename to carry (`os.chmod` there only toggles the read-only attribute)
and a symlink needs a privilege it does not grant by default. A sixth is half POSIX - a FIFO has no
Windows equivalent, a folder does - so only that half is guarded. `os.geteuid()` is asked only where there
is one (it is not defined on Windows) because evaluating it while this module was being imported made the
whole file a loader error there, and none of its tests ran (#3896).

Run from the repository root: python3 -m unittest discover -s tests -v
"""
import errno
import io
import os
from contextlib import redirect_stderr
from pathlib import Path
import stat
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

ROOT = Path(__file__).resolve().parents[1]
TOOLS = ROOT / "tools"
sys.path.insert(0, str(TOOLS))
import picture_file  # noqa: E402

OLD = b"\x89PNG\r\n\x1a\nOLD PICTURE, ALREADY IN THE REPOSITORY"

POSIX = os.name == "posix"
# The four cases below that read a mode bit or follow a symlink, and the FIFO half of a fifth, are POSIX
# ideas: Windows keeps no mode for a rename to carry and needs a privilege to make a link. Their decorators
# ask for an euid only where there is one (os.geteuid is not defined on Windows) because asking while this
# module was imported made the whole file a loader error there, and none of its cases ran (#3896).
IS_ROOT = POSIX and getattr(os, "geteuid", None) is not None and os.geteuid() == 0


class Encoder:
    """A stand-in for a Pillow image: `save()` writes `data`, then fails if `error` is given."""

    def __init__(self, data=b"\x89PNG\r\n\x1a\nNEW PICTURE", error=None):
        self.data, self.error = data, error
        self.seen = []

    def save(self, path, **options):
        self.seen.append((path, options))
        with open(path, "wb") as f:
            f.write(self.data)
            f.flush()
            if self.error is not None:
                raise self.error


class StagedWriteTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self._tmp.name)
        self.out = self.dir / "stats.png"

    def tearDown(self):
        self._tmp.cleanup()

    def leftovers(self):
        return sorted(p.name for p in self.dir.iterdir() if p != self.out)

    def assert_staged_write(self):
        encoder = Encoder()
        picture_file.save(encoder, str(self.out), optimize=True)
        self.assertEqual(self.out.read_bytes(), encoder.data)
        self.assertEqual(len(encoder.seen), 1)
        staged, options = encoder.seen[0]
        self.assertEqual(options, {"optimize": True})
        # The encoder is handed a file beside the destination with the same name, so Pillow picks the
        # format from the same suffix it would have seen.
        self.assertEqual(Path(staged).name, "stats.png")
        # Directory aliases (including macOS /var) need not have the same spelling.
        self.assertTrue(Path(staged).parent.parent.samefile(self.dir))
        self.assertEqual(self.leftovers(), [], "the staging folder outlived a successful write")

    def test_the_picture_lands_and_the_options_reach_the_encoder(self):
        self.assert_staged_write()

    @unittest.skipUnless(POSIX, "a directory symlink needs a privilege Windows does not grant")
    def test_a_destination_directory_symlink_keeps_the_same_staging_checks(self):
        with tempfile.TemporaryDirectory() as tmp:
            alias = Path(tmp) / "pictures"
            alias.symlink_to(self.dir, target_is_directory=True)
            self.dir = alias
            self.out = alias / "stats.png"
            self.assert_staged_write()

    def test_a_failed_encode_leaves_the_picture_that_was_there(self):
        self.out.write_bytes(OLD)
        with self.assertRaises(OSError) as caught:
            picture_file.save(Encoder(error=OSError(errno.ENOSPC, "No space left on device")), str(self.out))
        self.assertEqual(caught.exception.errno, errno.ENOSPC)
        self.assertEqual(self.out.read_bytes(), OLD, "a failed encode cut the old picture short")
        self.assertEqual(self.leftovers(), [], "a failed encode left its staging folder behind")

    @unittest.skipUnless(POSIX, "file modes are a POSIX idea")
    def test_an_existing_file_keeps_its_mode(self):
        self.out.write_bytes(OLD)
        os.chmod(self.out, 0o640)
        picture_file.save(Encoder(), str(self.out))
        self.assertEqual(stat.S_IMODE(os.stat(self.out).st_mode), 0o640)

    @unittest.skipUnless(POSIX, "file modes are a POSIX idea")
    def test_a_fresh_file_keeps_the_mode_open_left(self):
        umask = os.umask(0o022)
        os.umask(umask)
        picture_file.save(Encoder(), str(self.out))
        self.assertEqual(stat.S_IMODE(os.stat(self.out).st_mode), 0o666 & ~umask,
                         "a fresh picture should keep the mode open() left, not a staging file's")

    @unittest.skipUnless(POSIX, "a symlink needs a privilege Windows does not grant")
    def test_a_symlink_keeps_its_link_and_its_target_is_replaced(self):
        target = self.dir / "elsewhere.png"
        target.write_bytes(OLD)
        self.out.symlink_to(target)
        picture_file.save(Encoder(), str(self.out))
        self.assertTrue(self.out.is_symlink(), "the link itself was replaced by a plain file")
        self.assertEqual(target.read_bytes(), b"\x89PNG\r\n\x1a\nNEW PICTURE")

    def test_a_second_hard_link_is_refused_before_anything_is_encoded(self):
        self.out.write_bytes(OLD)
        other = self.dir / "same-picture.png"
        os.link(self.out, other)
        encoder = Encoder()
        with self.assertRaises(OSError) as caught:
            picture_file.save(encoder, str(self.out))
        self.assertIn("hard link", str(caught.exception))
        self.assertEqual(encoder.seen, [], "the encoder ran for a destination that was refused")
        self.assertEqual(self.out.read_bytes(), OLD)
        self.assertEqual(other.read_bytes(), OLD)

    def test_a_destination_that_is_not_a_regular_file_is_refused(self):
        # A FIFO is a POSIX idea (os.mkfifo is not defined on Windows); a folder is not, and both are
        # answered by the same check.
        if POSIX:
            fifo = self.dir / "a-pipe.png"
            os.mkfifo(fifo)
            with self.assertRaises(OSError) as caught:
                picture_file.save(Encoder(), str(fifo))
            self.assertIn("not a regular file", str(caught.exception))
            self.assertTrue(stat.S_ISFIFO(os.stat(fifo).st_mode))
        folder = self.dir / "a-folder.png"
        folder.mkdir()
        with self.assertRaises(OSError) as caught:
            picture_file.save(Encoder(), str(folder))
        self.assertIn("not a regular file", str(caught.exception))

    @unittest.skipIf(IS_ROOT, "root may write a file whose mode says otherwise")
    @unittest.skipUnless(POSIX, "read-only is a mode Windows does not keep")
    def test_a_read_only_file_is_refused_without_being_truncated(self):
        self.out.write_bytes(OLD)
        os.chmod(self.out, 0o444)
        encoder = Encoder()
        with self.assertRaises(OSError) as caught:
            picture_file.save(encoder, str(self.out))
        self.assertIn("cannot be written", str(caught.exception))
        self.assertEqual(encoder.seen, [])
        self.assertEqual(self.out.read_bytes(), OLD)

    def test_a_staging_folder_that_cannot_be_removed_after_the_rename_is_a_warning(self):
        # os.replace() has already published the file: a cleanup failure after it must not read as a run
        # that wrote nothing, which is what a caller reports for an OSError.
        class Stuck(tempfile.TemporaryDirectory):
            def __exit__(self, *exc):
                super().__exit__(*exc)
                raise OSError(errno.EACCES, "Permission denied")

        err = io.StringIO()
        with mock.patch.object(picture_file.tempfile, "TemporaryDirectory", Stuck), redirect_stderr(err):
            picture_file.save(Encoder(), str(self.out))
        self.assertEqual(self.out.read_bytes(), b"\x89PNG\r\n\x1a\nNEW PICTURE")
        self.assertIn("warning:", err.getvalue())
        self.assertIn("could not be removed", err.getvalue())


class WindowsPlatformTest(unittest.TestCase):
    """A platform without os.geteuid() must still be able to import this file (#3896)."""

    def test_the_file_imports_where_os_has_no_geteuid(self):
        # The euid's skip decorator was evaluated while this module was being imported, so on Windows - where
        # os has no geteuid to ask - the whole file was one loader error and none of its cases ran.
        # Deleting the attribute here is what that platform looks like: os.name stays posix, so the guard
        # short-circuits, and the old decorator called it and raised.
        program = "\n".join([
            "import importlib.util, os, sys",
            "if hasattr(os, 'geteuid'): del os.geteuid",
            f"spec = importlib.util.spec_from_file_location('staging', {str(Path(__file__).resolve())!r})",
            "module = importlib.util.module_from_spec(spec)",
            "spec.loader.exec_module(module)",
            "print(len([n for n in dir(module.StagedWriteTest) if n.startswith('test_')]))",
        ])
        done = subprocess.run([sys.executable, "-c", program], capture_output=True, text=True)
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertEqual(done.stdout.strip(), "10", "the file imported but lost its cases")
        self.assertNotIn("Traceback", done.stderr)


if __name__ == "__main__":
    unittest.main()
