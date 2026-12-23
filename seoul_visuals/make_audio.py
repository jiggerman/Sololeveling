"""Reproduce the original Ogg assets with NumPy and python-soundfile."""

from pathlib import Path
import argparse

import numpy as np
import soundfile


RATE = 22050
DESTINATION = Path(__file__).parent / "resources/assets/seoulvisuals/sounds"


def band(rng, size, low, high):
    """Periodic, band-limited noise. The first and last samples continue across a loop seam."""
    spectrum = np.fft.rfft(rng.standard_normal(size))
    freq = np.fft.rfftfreq(size, 1 / RATE)
    window = np.clip((freq - low) / max(low, 1), 0, 1) * np.clip((high - freq) / (high * 0.4), 0, 1)
    result = np.fft.irfft(spectrum * window, size)
    return result / np.max(np.abs(result))


def render():
    rng = np.random.default_rng(170079)
    size = 37 * RATE
    phase = np.arange(size) * (2 * np.pi / size)
    traffic = band(rng, size, 38, 290) * (0.50 + 0.19 * np.sin(3 * phase) + 0.16 * np.sin(7 * phase + 1.2))
    city = 0.26 * traffic + 0.052 * band(rng, size, 170, 770)

    size = 7 * RATE
    phase = np.arange(size) * (2 * np.pi / size)
    motor = band(rng, size, 52, 420) * (0.58 + 0.13 * np.sin(5 * phase) + 0.08 * np.sin(19 * phase))
    dry = 0.42 * motor + 0.135 * band(rng, size, 240, 1100)
    wet = 0.23 * motor + 0.28 * band(rng, size, 500, 3000)

    size = RATE
    time = np.arange(size) / RATE
    envelope = np.minimum(time * 32, 1.0) * np.exp(-5.4 * time) * np.minimum((1 - time) * 12, 1.0)
    brake = envelope * (0.42 * band(rng, size, 420, 2300) + 0.055 * np.sin(2 * np.pi * (110 - 48 * time) * time))
    envelope = np.clip(np.sin(5.8 * np.pi * (time + 0.04)), 0, 1) ** 2 * np.exp(-2.2 * time)
    ping = 0.22 * np.sin(2 * np.pi * 630 * time) + 0.067 * np.sin(2 * np.pi * 975 * time)
    crossing = envelope * (ping + 0.020 * band(rng, size, 350, 1900)) * np.minimum(time * 25, 1.0)
    return {"city": city, "tyres": dry, "tyres_wet": wet, "bus_stop": brake, "crossing": crossing}


if __name__ == "__main__":
    audio_files = render()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--only", choices=audio_files)
    choice = parser.parse_args().only
    DESTINATION.mkdir(parents=True, exist_ok=True)
    for name, audio in audio_files.items():
        if choice and name != choice:
            continue
        file = DESTINATION / f"{name}.ogg"
        with soundfile.SoundFile(file, "w", samplerate=RATE, channels=1, format="OGG", subtype="VORBIS") as stream:
            for start in range(0, len(audio), 4096):
                stream.write(audio[start:start + 4096].astype(np.float32))
        restored, rate = soundfile.read(file)
        assert rate == RATE and restored.shape == audio.shape and np.max(np.abs(restored)) < 0.99
        print(f"{file.name} {rate} Hz, {len(restored) / rate:.0f} s, mono")
