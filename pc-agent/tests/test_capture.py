import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from capture import ChangeTracker, dhash, fit_size, hamming


class FakeGray:
    def __init__(self, values, width=9, height=8):
        self.values = list(values)
        self.width = width
        self.height = height

    def convert(self, mode):
        assert mode == "L"
        return self

    def resize(self, size):
        assert size == (self.width, self.height)
        return self

    def getdata(self):
        return self.values


def make_image(values=None):
    if values is None:
        values = [0] * 72
    return FakeGray(values)


def test_dhash_identical_images_equal():
    img = make_image([(i * 37) % 256 for i in range(72)])
    assert dhash(img) == dhash(img)
    assert hamming(dhash(img), dhash(img)) == 0


def test_dhash_detects_single_bright_pixel():
    base = make_image([0] * 72)
    changed_values = [0] * 72
    changed_values[0] = 250
    changed = make_image(changed_values)
    h1 = dhash(base)
    h2 = dhash(changed)
    assert h1 != h2
    assert hamming(h1, h2) == 1


def test_hamming_math():
    assert hamming(0, 0) == 0
    assert hamming(0b1010, 0b0011) == 2
    assert hamming((1 << 64) - 1, 0) == 64


def test_arrange_size_keeps_aspect_ratio():
    assert fit_size(1920, 1080, 1024) == (1024, 576)
    assert fit_size(800, 600, 1024) == (800, 600)
    assert fit_size(4000, 3000, 512) == (512, 384)


def test_change_tracker_first_then_stable_then_changed():
    tracker = ChangeTracker(min_diff_bits=10)
    base = make_image([10] * 72)
    first, diff = tracker.update(1, base)
    assert first is True and diff == 64
    same, diff2 = tracker.update(1, base)
    assert same is False and diff2 == 0

    changed_values = [10] * 72
    changed_values[0] = 250
    changed = make_image(changed_values)
    tracker_sensitive = ChangeTracker(min_diff_bits=1)
    assert tracker_sensitive.update(2, base)[0] is True
    assert tracker_sensitive.update(2, changed) == (True, 1)
    assert tracker.update(3, base)[0] is True
    assert tracker.update(3, changed)[0] is False  # 1 bit < limiar 10


def test_change_tracker_reset():
    tracker = ChangeTracker()
    img = make_image([50] * 72)
    assert tracker.update(1, img)[0] is True
    tracker.reset(1)
    assert tracker.update(1, img)[0] is True
